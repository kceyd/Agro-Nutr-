package cl.duoc.nutriexpert.usuarios.service;

import cl.duoc.nutriexpert.usuarios.dto.LoginRequest;
import cl.duoc.nutriexpert.usuarios.dto.RegistroRequest;
import cl.duoc.nutriexpert.usuarios.dto.UsuarioResponse;
import cl.duoc.nutriexpert.usuarios.dto.UsuarioUpdateRequest;
import cl.duoc.nutriexpert.usuarios.exception.CorreoDuplicadoException;
import cl.duoc.nutriexpert.usuarios.exception.CredencialesInvalidasException;
import cl.duoc.nutriexpert.usuarios.exception.RecursoNoEncontradoException;
import cl.duoc.nutriexpert.usuarios.model.Rol;
import cl.duoc.nutriexpert.usuarios.model.Usuario;
import cl.duoc.nutriexpert.usuarios.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Pruebas unitarias de UsuarioService con BCrypt real y repositorio simulado. */
@ExtendWith(MockitoExtension.class)
class UsuarioServiceTest {

    @Mock
    private UsuarioRepository repo;

    // Costo 4 (el mínimo) para que las pruebas sean rápidas; el servicio real usa el costo por defecto.
    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);

    private UsuarioService service;

    @BeforeEach
    void setUp() {
        service = new UsuarioService(repo, encoder);
    }

    private Usuario usuario(String correo, Rol rol, String clave) {
        return new Usuario("Ana Pérez", correo, rol, encoder.encode(clave));
    }

    @Test
    void registrarGuardaCorreoEnMinusculasYClaveHasheada() {
        when(repo.existsByCorreo("ana@campo.cl")).thenReturn(false);
        when(repo.save(any(Usuario.class))).thenAnswer(inv -> inv.getArgument(0));

        UsuarioResponse r = service.registrar(
                new RegistroRequest("  Ana Pérez ", "  Ana@Campo.CL ", "Clave1234", Rol.AGRICULTOR));

        ArgumentCaptor<Usuario> captor = ArgumentCaptor.forClass(Usuario.class);
        verify(repo).save(captor.capture());
        Usuario guardado = captor.getValue();
        assertThat(guardado.getCorreo()).isEqualTo("ana@campo.cl");
        assertThat(guardado.getNombre()).isEqualTo("Ana Pérez");
        assertThat(guardado.getPasswordHash()).isNotEqualTo("Clave1234").startsWith("$2a$");
        assertThat(encoder.matches("Clave1234", guardado.getPasswordHash())).isTrue();
        assertThat(r.rol()).isEqualTo(Rol.AGRICULTOR);
    }

    @Test
    void registrarConCorreoExistenteLanzaCorreoDuplicado() {
        when(repo.existsByCorreo("ana@campo.cl")).thenReturn(true);

        assertThatThrownBy(() -> service.registrar(
                new RegistroRequest("Ana", "ana@campo.cl", "Clave1234", Rol.AGRICULTOR)))
                .isInstanceOf(CorreoDuplicadoException.class);
        verify(repo, never()).save(any());
    }

    @Test
    void loginCorrectoDevuelveElUsuario() {
        when(repo.findByCorreo("ana@campo.cl"))
                .thenReturn(Optional.of(usuario("ana@campo.cl", Rol.ASESOR, "Clave1234")));

        UsuarioResponse r = service.login(new LoginRequest(" ANA@campo.cl ", "Clave1234", Rol.ASESOR));

        assertThat(r.correo()).isEqualTo("ana@campo.cl");
        assertThat(r.rol()).isEqualTo(Rol.ASESOR);
    }

    @Test
    void loginConClaveIncorrectaFalla() {
        when(repo.findByCorreo("ana@campo.cl"))
                .thenReturn(Optional.of(usuario("ana@campo.cl", Rol.ASESOR, "Clave1234")));

        assertThatThrownBy(() -> service.login(new LoginRequest("ana@campo.cl", "Otra9999", Rol.ASESOR)))
                .isInstanceOf(CredencialesInvalidasException.class);
    }

    @Test
    void loginConOtroPerfilFalla() {
        when(repo.findByCorreo("ana@campo.cl"))
                .thenReturn(Optional.of(usuario("ana@campo.cl", Rol.ASESOR, "Clave1234")));

        assertThatThrownBy(() -> service.login(new LoginRequest("ana@campo.cl", "Clave1234", Rol.AGRICULTOR)))
                .isInstanceOf(CredencialesInvalidasException.class);
    }

    @Test
    void loginDeUsuarioDesactivadoFalla() {
        Usuario inactivo = usuario("ana@campo.cl", Rol.ASESOR, "Clave1234");
        inactivo.setActivo(false);
        when(repo.findByCorreo("ana@campo.cl")).thenReturn(Optional.of(inactivo));

        assertThatThrownBy(() -> service.login(new LoginRequest("ana@campo.cl", "Clave1234", Rol.ASESOR)))
                .isInstanceOf(CredencialesInvalidasException.class);
    }

    @Test
    void loginConCorreoInexistenteFallaConElMismoMensaje() {
        when(repo.findByCorreo("nadie@campo.cl")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.login(new LoginRequest("nadie@campo.cl", "Clave1234", Rol.ASESOR)))
                .isInstanceOf(CredencialesInvalidasException.class)
                .hasMessage("Correo, contraseña o perfil incorrecto");
    }

    @Test
    void listarPorRolUsaLaConsultaFiltrada() {
        when(repo.listarPorRol(Rol.ASESOR)).thenReturn(List.of(usuario("a@x.cl", Rol.ASESOR, "Clave1234")));

        assertThat(service.listar(Rol.ASESOR)).hasSize(1);
        verify(repo, never()).findAll();
    }

    @Test
    void actualizarCambiaNombreRolYEstado() {
        Usuario u = usuario("ana@campo.cl", Rol.AGRICULTOR, "Clave1234");
        when(repo.findById(1L)).thenReturn(Optional.of(u));
        when(repo.save(u)).thenReturn(u);

        UsuarioResponse r = service.actualizar(1L, new UsuarioUpdateRequest(" Ana P. ", Rol.ASESOR, false));

        assertThat(r.nombre()).isEqualTo("Ana P.");
        assertThat(r.rol()).isEqualTo(Rol.ASESOR);
        assertThat(r.activo()).isFalse();
    }

    @Test
    void eliminarUsuarioInexistenteLanza404() {
        when(repo.findById(9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.eliminar(9L)).isInstanceOf(RecursoNoEncontradoException.class);
    }
}

package cl.duoc.nutriexpert.usuarios.controller;

import cl.duoc.nutriexpert.usuarios.dto.UsuarioResponse;
import cl.duoc.nutriexpert.usuarios.exception.CorreoDuplicadoException;
import cl.duoc.nutriexpert.usuarios.exception.CredencialesInvalidasException;
import cl.duoc.nutriexpert.usuarios.model.Rol;
import cl.duoc.nutriexpert.usuarios.service.UsuarioService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(UsuarioController.class)
class UsuarioControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private UsuarioService service;

    private final UsuarioResponse ana =
            new UsuarioResponse(1L, "Ana Pérez", "ana@campo.cl", Rol.AGRICULTOR, true, LocalDateTime.now());

    @Test
    void registroValidoDevuelve201SinLaClave() throws Exception {
        when(service.registrar(any())).thenReturn(ana);

        mvc.perform(post("/api/usuarios/registro").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"Ana Pérez\",\"correo\":\"ana@campo.cl\","
                                + "\"password\":\"Clave1234\",\"rol\":\"AGRICULTOR\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.correo").value("ana@campo.cl"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void registroConClaveDebilDevuelve400() throws Exception {
        mvc.perform(post("/api/usuarios/registro").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"Ana Pérez\",\"correo\":\"ana@campo.cl\","
                                + "\"password\":\"corta\",\"rol\":\"AGRICULTOR\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detalles.password").value("Mínimo 8 caracteres, una mayúscula y un número"));
        verify(service, never()).registrar(any());
    }

    @Test
    void registroConCorreoInvalidoDevuelve400() throws Exception {
        mvc.perform(post("/api/usuarios/registro").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"Ana Pérez\",\"correo\":\"no-es-correo\","
                                + "\"password\":\"Clave1234\",\"rol\":\"AGRICULTOR\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detalles.correo").exists());
    }

    @Test
    void registroDuplicadoDevuelve409() throws Exception {
        when(service.registrar(any())).thenThrow(new CorreoDuplicadoException("ana@campo.cl"));

        mvc.perform(post("/api/usuarios/registro").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"Ana Pérez\",\"correo\":\"ana@campo.cl\","
                                + "\"password\":\"Clave1234\",\"rol\":\"AGRICULTOR\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void loginCorrectoDevuelve200() throws Exception {
        when(service.login(any())).thenReturn(ana);

        mvc.perform(post("/api/usuarios/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"correo\":\"ana@campo.cl\",\"password\":\"Clave1234\",\"rol\":\"AGRICULTOR\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Ana Pérez"));
    }

    @Test
    void loginIncorrectoDevuelve401() throws Exception {
        when(service.login(any())).thenThrow(new CredencialesInvalidasException());

        mvc.perform(post("/api/usuarios/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"correo\":\"ana@campo.cl\",\"password\":\"Mala1234\",\"rol\":\"AGRICULTOR\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.mensaje").value("Correo, contraseña o perfil incorrecto"));
    }

    @Test
    void loginConRolInexistenteDevuelve400() throws Exception {
        mvc.perform(post("/api/usuarios/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"correo\":\"ana@campo.cl\",\"password\":\"Clave1234\",\"rol\":\"ADMIN\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void listarPorRolDevuelve200() throws Exception {
        when(service.listar(Rol.AGRICULTOR)).thenReturn(List.of(ana));

        mvc.perform(get("/api/usuarios").param("rol", "AGRICULTOR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].rol").value("AGRICULTOR"));
    }
}

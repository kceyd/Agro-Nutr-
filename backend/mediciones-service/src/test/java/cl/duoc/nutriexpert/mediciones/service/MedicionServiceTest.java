package cl.duoc.nutriexpert.mediciones.service;

import cl.duoc.nutriexpert.mediciones.dto.MedicionRequest;
import cl.duoc.nutriexpert.mediciones.dto.MedicionResponse;
import cl.duoc.nutriexpert.mediciones.dto.ResumenResponse;
import cl.duoc.nutriexpert.mediciones.exception.RecursoNoEncontradoException;
import cl.duoc.nutriexpert.mediciones.model.Medicion;
import cl.duoc.nutriexpert.mediciones.repository.CultivoTotal;
import cl.duoc.nutriexpert.mediciones.repository.MedicionRepository;
import jakarta.validation.Validation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MedicionServiceTest {

    @Mock
    private MedicionRepository repo;

    private MedicionService service;

    @BeforeEach
    void setUp() {
        service = new MedicionService(repo, Validation.buildDefaultValidatorFactory().getValidator());
    }

    /** Medición válida (rangos de Validacion.kt) con el pH indicado. */
    private MedicionRequest req(Integer idLocal, double ph, boolean validada) {
        return new MedicionRequest(idLocal, 1, " Palto ", " Floración ",
                ph, 1.2, 25.0, 15.0, 150.0, 120.0, 40.0, 1_700_000_000_000L, validada);
    }

    private void saveDevuelveLoMismo() {
        when(repo.save(any(Medicion.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void crearCopiaTodosLosCamposYRecortaTextos() {
        saveDevuelveLoMismo();

        MedicionResponse r = service.crear(req(10, 6.5, false));

        assertThat(r.idLocal()).isEqualTo(10);
        assertThat(r.cultivo()).isEqualTo("Palto");
        assertThat(r.etapa()).isEqualTo("Floración");
        assertThat(r.ph()).isEqualTo(6.5);
        assertThat(r.k()).isEqualTo(150.0);
        assertThat(r.fechaMillis()).isEqualTo(1_700_000_000_000L);
        assertThat(r.validada()).isFalse();
    }

    @Test
    void listarSinPredioOrdenaPorFechaDescendente() {
        when(repo.findAll(any(Sort.class))).thenReturn(List.of());

        service.listar(null);

        verify(repo).findAll(Sort.by(Sort.Direction.DESC, "fechaMillis"));
    }

    @Test
    void listarPorPredioUsaLaConsultaDelPredio() {
        when(repo.findByPredioIdOrderByFechaMillisDesc(3)).thenReturn(List.of(new Medicion()));

        assertThat(service.listar(3)).hasSize(1);
    }

    @Test
    void sincronizarNuevaLaCrea() {
        when(repo.findByIdLocal(10)).thenReturn(Optional.empty());
        saveDevuelveLoMismo();

        List<MedicionResponse> r = service.sincronizar(List.of(req(10, 6.5, false)));

        assertThat(r).singleElement().extracting(MedicionResponse::idLocal).isEqualTo(10);
    }

    @Test
    void sincronizarExistenteLaActualizaSinDuplicar() {
        Medicion existente = new Medicion();
        existente.setIdLocal(10);
        existente.setValidada(false);
        when(repo.findByIdLocal(10)).thenReturn(Optional.of(existente));
        saveDevuelveLoMismo();

        // El asesor validó la medición en la app y esta se reenvía.
        service.sincronizar(List.of(req(10, 6.5, true)));

        verify(repo).save(existente);
        assertThat(existente.isValidada()).isTrue();
    }

    @Test
    void sincronizarSinIdLocalSiempreCreaUnaNueva() {
        saveDevuelveLoMismo();

        service.sincronizar(List.of(req(null, 6.5, false)));

        verify(repo, never()).findByIdLocal(any());
        verify(repo).save(any(Medicion.class));
    }

    @Test
    void sincronizarRechazaElLoteSiUnPhEstaFueraDeRango() {
        List<MedicionRequest> lote = List.of(req(1, 6.5, false), req(2, 12.0, false));

        assertThatThrownBy(() -> service.sincronizar(lote))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("idLocal=2")
                .hasMessageContaining("ph");
        verify(repo, never()).save(any());
    }

    @Test
    void validarMarcaLaMedicion() {
        Medicion m = new Medicion();
        when(repo.findById(5L)).thenReturn(Optional.of(m));
        saveDevuelveLoMismo();

        assertThat(service.validar(5L).validada()).isTrue();
    }

    @Test
    void validarInexistenteLanza404() {
        when(repo.findById(5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.validar(5L)).isInstanceOf(RecursoNoEncontradoException.class);
    }

    @Test
    void resumenCuentaValidadasYPorCultivo() {
        when(repo.countByValidada(true)).thenReturn(2L);
        when(repo.countByValidada(false)).thenReturn(3L);
        CultivoTotal palto = mock(CultivoTotal.class);
        when(palto.getCultivo()).thenReturn("Palto");
        when(palto.getTotal()).thenReturn(5L);
        when(repo.contarPorCultivo()).thenReturn(List.of(palto));

        ResumenResponse r = service.resumen();

        assertThat(r.total()).isEqualTo(5);
        assertThat(r.validadas()).isEqualTo(2);
        assertThat(r.sinValidar()).isEqualTo(3);
        assertThat(r.porCultivo()).containsExactly(new ResumenResponse.PorCultivo("Palto", 5));
    }
}

package cl.duoc.nutriexpert.predios.service;

import cl.duoc.nutriexpert.predios.dto.PredioRequest;
import cl.duoc.nutriexpert.predios.dto.PredioResponse;
import cl.duoc.nutriexpert.predios.dto.PredioSyncRequest;
import cl.duoc.nutriexpert.predios.dto.ResumenResponse;
import cl.duoc.nutriexpert.predios.exception.RecursoNoEncontradoException;
import cl.duoc.nutriexpert.predios.model.Predio;
import cl.duoc.nutriexpert.predios.repository.PredioRepository;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Pruebas unitarias de PredioService: el repositorio es un mock, no se usa MySQL. */
@ExtendWith(MockitoExtension.class)
class PredioServiceTest {

    @Mock
    private PredioRepository repo;

    private PredioService service;

    @BeforeEach
    void setUp() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        service = new PredioService(repo, validator);
    }

    @Test
    void listarSinFiltroDevuelveTodos() {
        when(repo.findAll()).thenReturn(List.of(new Predio(1, "Fundo Sur", 12.0), new Predio(2, "El Olivar", 4.5)));

        List<PredioResponse> lista = service.listar(null);

        assertThat(lista).extracting(PredioResponse::nombre).containsExactly("Fundo Sur", "El Olivar");
        verify(repo, never()).findByNombreContainingIgnoreCaseOrderByNombreAsc(any());
    }

    @Test
    void listarConFiltroBuscaPorNombreSinEspacios() {
        when(repo.findByNombreContainingIgnoreCaseOrderByNombreAsc("olivar"))
                .thenReturn(List.of(new Predio(2, "El Olivar", 4.5)));

        List<PredioResponse> lista = service.listar("  olivar ");

        assertThat(lista).hasSize(1);
        assertThat(lista.get(0).nombre()).isEqualTo("El Olivar");
    }

    @Test
    void crearGuardaElNombreRecortado() {
        when(repo.save(any(Predio.class))).thenAnswer(inv -> inv.getArgument(0));

        PredioResponse r = service.crear(new PredioRequest("  Parcela 7  ", 3.2));

        assertThat(r.nombre()).isEqualTo("Parcela 7");
        assertThat(r.superficieHa()).isEqualTo(3.2);
        assertThat(r.idLocal()).isNull();
    }

    @Test
    void obtenerUnPredioQueNoExisteLanzaExcepcion() {
        when(repo.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.obtener(99L))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .hasMessageContaining("99");
    }

    @Test
    void actualizarCambiaNombreYSuperficie() {
        Predio existente = new Predio(1, "Viejo", 1.0);
        when(repo.findById(1L)).thenReturn(Optional.of(existente));
        when(repo.save(existente)).thenReturn(existente);

        PredioResponse r = service.actualizar(1L, new PredioRequest("Nuevo nombre", 8.0));

        assertThat(r.nombre()).isEqualTo("Nuevo nombre");
        assertThat(r.superficieHa()).isEqualTo(8.0);
    }

    @Test
    void eliminarBorraElPredioEncontrado() {
        Predio existente = new Predio(1, "Fundo Sur", 12.0);
        when(repo.findById(1L)).thenReturn(Optional.of(existente));

        service.eliminar(1L);

        verify(repo).delete(existente);
    }

    @Test
    void sincronizarCreaLosPrediosNuevos() {
        when(repo.findByIdLocal(5)).thenReturn(Optional.empty());
        when(repo.save(any(Predio.class))).thenAnswer(inv -> inv.getArgument(0));

        List<PredioResponse> r = service.sincronizar(List.of(new PredioSyncRequest(5, "Lote Norte", 2.0)));

        assertThat(r).hasSize(1);
        assertThat(r.get(0).idLocal()).isEqualTo(5);
        assertThat(r.get(0).nombre()).isEqualTo("Lote Norte");
    }

    @Test
    void sincronizarDosVecesNoDuplicaSinoQueActualiza() {
        Predio yaGuardado = new Predio(5, "Lote Norte", 2.0);
        when(repo.findByIdLocal(5)).thenReturn(Optional.of(yaGuardado));
        when(repo.save(any(Predio.class))).thenAnswer(inv -> inv.getArgument(0));

        service.sincronizar(List.of(new PredioSyncRequest(5, "Lote Norte (editado)", 2.5)));

        ArgumentCaptor<Predio> captor = ArgumentCaptor.forClass(Predio.class);
        verify(repo).save(captor.capture());
        assertThat(captor.getValue()).isSameAs(yaGuardado);
        assertThat(yaGuardado.getNombre()).isEqualTo("Lote Norte (editado)");
        assertThat(yaGuardado.getSuperficieHa()).isEqualTo(2.5);
    }

    @Test
    void sincronizarRechazaElLoteCompletoSiUnPredioEsInvalido() {
        List<PredioSyncRequest> lote = List.of(
                new PredioSyncRequest(1, "Fundo Sur", 12.0),
                new PredioSyncRequest(2, "X", -3.0) // nombre corto y superficie negativa
        );

        assertThatThrownBy(() -> service.sincronizar(lote))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("idLocal=2");
        verify(repo, never()).save(any());
    }

    @Test
    void resumenSumaPrediosYSuperficie() {
        when(repo.count()).thenReturn(3L);
        when(repo.sumarSuperficie()).thenReturn(19.5);

        ResumenResponse r = service.resumen();

        assertThat(r.totalPredios()).isEqualTo(3);
        assertThat(r.superficieTotalHa()).isEqualTo(19.5);
    }
}

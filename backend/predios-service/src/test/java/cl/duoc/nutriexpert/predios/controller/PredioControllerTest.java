package cl.duoc.nutriexpert.predios.controller;

import cl.duoc.nutriexpert.predios.dto.PredioResponse;
import cl.duoc.nutriexpert.predios.dto.ResumenResponse;
import cl.duoc.nutriexpert.predios.exception.RecursoNoEncontradoException;
import cl.duoc.nutriexpert.predios.service.PredioService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Pruebas de la capa web: rutas, códigos HTTP y validación. El servicio es un mock. */
@WebMvcTest(PredioController.class)
class PredioControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private PredioService service;

    private PredioResponse predio(long id, String nombre) {
        return new PredioResponse(id, (int) id, nombre, 10.0, LocalDateTime.now());
    }

    @Test
    void getListaDevuelve200ConLosPredios() throws Exception {
        when(service.listar(null)).thenReturn(List.of(predio(1, "Fundo Sur")));

        mvc.perform(get("/api/predios"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].nombre").value("Fundo Sur"));
    }

    @Test
    void getPorIdInexistenteDevuelve404() throws Exception {
        when(service.obtener(7L)).thenThrow(new RecursoNoEncontradoException("No existe el predio con id 7"));

        mvc.perform(get("/api/predios/7"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.mensaje").value("No existe el predio con id 7"));
    }

    @Test
    void postValidoDevuelve201() throws Exception {
        when(service.crear(any())).thenReturn(predio(4, "Parcela 7"));

        mvc.perform(post("/api/predios").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"Parcela 7\",\"superficieHa\":3.2}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(4));
    }

    @Test
    void postInvalidoDevuelve400ConElErrorDeCadaCampo() throws Exception {
        mvc.perform(post("/api/predios").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"\",\"superficieHa\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detalles.nombre").exists())
                .andExpect(jsonPath("$.detalles.superficieHa").value("La superficie debe ser mayor a 0"));
        verify(service, never()).crear(any());
    }

    @Test
    void deleteDevuelve204() throws Exception {
        mvc.perform(delete("/api/predios/1")).andExpect(status().isNoContent());
        verify(service).eliminar(1L);
    }

    @Test
    void syncDevuelve200() throws Exception {
        when(service.sincronizar(anyList())).thenReturn(List.of(predio(1, "Fundo Sur")));

        mvc.perform(post("/api/predios/sync").contentType(MediaType.APPLICATION_JSON)
                        .content("[{\"idLocal\":1,\"nombre\":\"Fundo Sur\",\"superficieHa\":12.0}]"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].idLocal").value(1));
    }

    @Test
    void syncConPredioInvalidoDevuelve400() throws Exception {
        when(service.sincronizar(anyList())).thenThrow(new IllegalArgumentException("Predio inválido (idLocal=2)"));

        mvc.perform(post("/api/predios/sync").contentType(MediaType.APPLICATION_JSON)
                        .content("[{\"idLocal\":2,\"nombre\":\"X\",\"superficieHa\":-1}]"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void resumenDevuelveTotales() throws Exception {
        when(service.resumen()).thenReturn(new ResumenResponse(3, 19.5));

        mvc.perform(get("/api/predios/resumen"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalPredios").value(3))
                .andExpect(jsonPath("$.superficieTotalHa").value(19.5));
    }
}

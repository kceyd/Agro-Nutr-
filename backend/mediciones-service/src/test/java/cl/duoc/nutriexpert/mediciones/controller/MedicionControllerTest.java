package cl.duoc.nutriexpert.mediciones.controller;

import cl.duoc.nutriexpert.mediciones.dto.MedicionResponse;
import cl.duoc.nutriexpert.mediciones.exception.RecursoNoEncontradoException;
import cl.duoc.nutriexpert.mediciones.service.MedicionService;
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

@WebMvcTest(MedicionController.class)
class MedicionControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private MedicionService service;

    private static final String MEDICION_JSON = "{\"idLocal\":10,\"predioId\":1,\"cultivo\":\"Palto\","
            + "\"etapa\":\"Floración\",\"ph\":6.5,\"ce\":1.2,\"n\":25,\"p\":15,\"k\":150,\"ca\":120,\"mg\":40,"
            + "\"fechaMillis\":1700000000000,\"validada\":false}";

    private MedicionResponse medicion(boolean validada) {
        return new MedicionResponse(1L, 10, 1, "Palto", "Floración",
                6.5, 1.2, 25.0, 15.0, 150.0, 120.0, 40.0, 1_700_000_000_000L, validada, LocalDateTime.now());
    }

    @Test
    void listarPorPredioDevuelve200() throws Exception {
        when(service.listar(1)).thenReturn(List.of(medicion(false)));

        mvc.perform(get("/api/mediciones").param("predioId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].cultivo").value("Palto"));
    }

    @Test
    void crearValidaDevuelve201() throws Exception {
        when(service.crear(any())).thenReturn(medicion(false));

        mvc.perform(post("/api/mediciones").contentType(MediaType.APPLICATION_JSON).content(MEDICION_JSON))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.idLocal").value(10));
    }

    @Test
    void crearConPhFueraDeRangoDevuelve400() throws Exception {
        mvc.perform(post("/api/mediciones").contentType(MediaType.APPLICATION_JSON)
                        .content(MEDICION_JSON.replace("\"ph\":6.5", "\"ph\":14")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detalles.ph").exists());
        verify(service, never()).crear(any());
    }

    @Test
    void syncDevuelve200() throws Exception {
        when(service.sincronizar(anyList())).thenReturn(List.of(medicion(false)));

        mvc.perform(post("/api/mediciones/sync").contentType(MediaType.APPLICATION_JSON)
                        .content("[" + MEDICION_JSON + "]"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void validarDevuelveLaMedicionValidada() throws Exception {
        when(service.validar(1L)).thenReturn(medicion(true));

        mvc.perform(patch("/api/mediciones/1/validar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.validada").value(true));
    }

    @Test
    void obtenerInexistenteDevuelve404() throws Exception {
        when(service.obtener(9L)).thenThrow(new RecursoNoEncontradoException("No existe la medición con id 9"));

        mvc.perform(get("/api/mediciones/9")).andExpect(status().isNotFound());
    }

    @Test
    void idNoNumericoDevuelve400() throws Exception {
        mvc.perform(get("/api/mediciones/abc")).andExpect(status().isBadRequest());
    }

    @Test
    void eliminarDevuelve204() throws Exception {
        mvc.perform(delete("/api/mediciones/1")).andExpect(status().isNoContent());
        verify(service).eliminar(1L);
    }
}

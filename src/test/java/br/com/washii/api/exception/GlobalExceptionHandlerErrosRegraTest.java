package br.com.washii.api.exception;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Garante que regras de negócio e recursos inexistentes respondem com o status
 * correto (400/404) em vez de caírem no handler genérico de Exception (500).
 * Ver issue #107.
 */
class GlobalExceptionHandlerErrosRegraTest {

    @RestController
    static class ControllerFalso {
        @GetMapping("/teste/recurso-inexistente")
        void recursoInexistente() {
            throw new ResourceNotFoundException("Lava Jato não encontrado com o id = 1");
        }

        @GetMapping("/teste/regra-negocio")
        void regraNegocio() {
            throw new ValidationException(
                    "Não é possível um cliente avaliar um serviço o qual ainda não tenha usado");
        }
    }

    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new ControllerFalso())
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @Test
    void recursoInexistenteDeveResponder404() throws Exception {
        mockMvc.perform(get("/teste/recurso-inexistente"))
                .andExpect(status().isNotFound());
    }

    @Test
    void regraDeNegocioDeveResponder400() throws Exception {
        mockMvc.perform(get("/teste/regra-negocio"))
                .andExpect(status().isBadRequest());
    }
}

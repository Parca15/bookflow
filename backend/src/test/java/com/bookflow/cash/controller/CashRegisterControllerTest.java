package com.bookflow.cash.controller;

import com.bookflow.cash.dto.response.CashRegisterResponse;
import com.bookflow.cash.service.CashRegisterService;
import com.bookflow.common.exception.ResourceNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CashRegisterControllerTest {

    @Mock
    private CashRegisterService cashRegisterService;

    @InjectMocks
    private CashRegisterController controller;

    @Test
    void sinCajaAbiertaRespondeNoContent() {
        when(cashRegisterService.findOpen(7L))
            .thenThrow(new ResourceNotFoundException("La empresa no tiene una caja abierta."));

        ResponseEntity<CashRegisterResponse> response = controller.findOpen(7L);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(response.getBody()).isNull();
    }

    @Test
    void conCajaAbiertaLaDevuelve() {
        CashRegisterResponse open = new CashRegisterResponse();
        when(cashRegisterService.findOpen(7L)).thenReturn(open);

        ResponseEntity<CashRegisterResponse> response = controller.findOpen(7L);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isSameAs(open);
    }
}

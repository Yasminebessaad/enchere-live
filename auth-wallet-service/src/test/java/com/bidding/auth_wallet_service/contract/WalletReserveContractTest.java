package com.bidding.auth_wallet_service.contract;

import com.bidding.auth_wallet_service.controller.AuthWalletController;
import com.bidding.auth_wallet_service.dto.AuthDtos.WalletOperationResponse;
import com.bidding.auth_wallet_service.service.WalletService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AuthWalletController.class)
@AutoConfigureMockMvc(addFilters = false)
class WalletReserveContractTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private WalletService walletService;

    @Test
    void shouldHonorReserveFundsContract() throws Exception {
        // Contrat attendu : POST /api/wallets/2/reserve avec {"amount": 500}
        // Réponse attendue : 200 OK + JSON {"userId": 2, "status": "RESERVED", "availableBalance": 4500.00, "reservedBalance": 500.00}
        WalletOperationResponse contractResponse = new WalletOperationResponse(
                2L,
                "RESERVED",
                new BigDecimal("4500.00"),
                new BigDecimal("500.00")
        );

        when(walletService.reserveFunds(eq(2L), eq(new BigDecimal("500"))))
                .thenReturn(contractResponse);

        mockMvc.perform(post("/api/wallets/2/reserve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "amount": 500
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(2))
                .andExpect(jsonPath("$.status").value("RESERVED"))
                .andExpect(jsonPath("$.availableBalance").value(4500.00))
                .andExpect(jsonPath("$.reservedBalance").value(500.00));
    }
}
package com.ecommerce.paiement.integration;

import com.ecommerce.paiement.client.CommandeClient;
import com.ecommerce.paiement.client.dto.CommandeClientResponse;
import com.ecommerce.paiement.entity.enums.StatutPaiement;
import com.ecommerce.paiement.repository.PaiementRepository;
import com.ecommerce.paiement.security.GatewayHeaders;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Test d'intégration : l'application complète sur un vrai Postgres (Testcontainers).
 * Seul l'appel HTTP vers commande-service est simulé (CommandeClient), il est couvert par ses propres tests.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class PaiementApiIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    private static final String SECRET = "dev-gateway-secret-change-me";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private PaiementRepository paiementRepository;

    @MockitoBean
    private CommandeClient commandeClient;

    @BeforeEach
    void setUp() {
        paiementRepository.deleteAll();
        given(commandeClient.recupererPourUtilisateur(1L))
                .willReturn(new CommandeClientResponse(1L, "client-a", "EN_ATTENTE_PAIEMENT", new BigDecimal("279.79")));
    }

    private static RequestPostProcessor viaKong(String sub, String roles) {
        return request -> {
            request.addHeader(GatewayHeaders.USER_ID, sub);
            request.addHeader(GatewayHeaders.ROLE_ID, roles);
            request.addHeader(GatewayHeaders.GATEWAY_SECRET, SECRET);
            return request;
        };
    }

    private static String paiement(String moyen, String carte) {
        return carte == null
                ? "{\"commandeId\":1,\"moyen\":\"%s\"}".formatted(moyen)
                : "{\"commandeId\":1,\"moyen\":\"%s\",\"numeroCarte\":\"%s\"}".formatted(moyen, carte);
    }

    @Test
    void paiementParCarte_accepte_enregistreEnBase_sansLeNumeroComplet() throws Exception {
        mockMvc.perform(post("/api/paiements").with(viaKong("client-a", "CLIENT"))
                        .contentType(MediaType.APPLICATION_JSON).content(paiement("CARTE", "4111111111111111")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statut").value("ACCEPTE"))
                .andExpect(jsonPath("$.montant").value(279.79))
                .andExpect(jsonPath("$.carteMasquee").value("**** **** **** 1111"));

        assertThat(paiementRepository.findAll()).singleElement().satisfies(p -> {
            assertThat(p.getStatut()).isEqualTo(StatutPaiement.ACCEPTE);
            assertThat(p.getCarteMasquee()).doesNotContain("4111111111111111");
        });
        verify(commandeClient).marquerPayee(1L);
    }

    @Test
    void secondPaiementDeLaMemeCommande_409() throws Exception {
        mockMvc.perform(post("/api/paiements").with(viaKong("client-a", "CLIENT"))
                        .contentType(MediaType.APPLICATION_JSON).content(paiement("PAYPAL", null)))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/paiements").with(viaKong("client-a", "CLIENT"))
                        .contentType(MediaType.APPLICATION_JSON).content(paiement("PAYPAL", null)))
                .andExpect(status().isConflict());

        assertThat(paiementRepository.count()).isEqualTo(1);
    }

    @Test
    void carteRefusee_enregistreeRefusee_commandeNonPayee() throws Exception {
        mockMvc.perform(post("/api/paiements").with(viaKong("client-a", "CLIENT"))
                        .contentType(MediaType.APPLICATION_JSON).content(paiement("CARTE", "4111111111110000")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statut").value("REFUSE"));

        verify(commandeClient, never()).marquerPayee(1L);
    }

    @Test
    void numeroDeCarteInvalide_400() throws Exception {
        mockMvc.perform(post("/api/paiements").with(viaKong("client-a", "CLIENT"))
                        .contentType(MediaType.APPLICATION_JSON).content(paiement("CARTE", "1234")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void historique_clientSeulementLeSien_adminTout() throws Exception {
        mockMvc.perform(post("/api/paiements").with(viaKong("client-a", "CLIENT"))
                        .contentType(MediaType.APPLICATION_JSON).content(paiement("PAYPAL", null)))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/paiements").param("clientId", "client-a").with(viaKong("client-a", "CLIENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));
        mockMvc.perform(get("/api/paiements").param("clientId", "client-a").with(viaKong("client-b", "CLIENT")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/paiements").with(viaKong("admin", "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));
    }
}

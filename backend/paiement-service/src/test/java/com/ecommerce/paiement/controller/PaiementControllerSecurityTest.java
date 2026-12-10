package com.ecommerce.paiement.controller;

import com.ecommerce.paiement.dto.response.PaiementResponse;
import com.ecommerce.paiement.entity.enums.MoyenPaiement;
import com.ecommerce.paiement.entity.enums.StatutPaiement;
import com.ecommerce.paiement.security.GatewayHeaders;
import com.ecommerce.paiement.security.SecurityConfig;
import com.ecommerce.paiement.service.PaiementService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Vérifie les règles @PreAuthorize / @PostAuthorize de la ressource /api/paiements pour chaque rôle. */
@WebMvcTest(PaiementController.class)
@Import(SecurityConfig.class)
class PaiementControllerSecurityTest {

    private static final String PAIEMENT_JSON = """
            {"commandeId":1,"moyen":"CARTE","numeroCarte":"4242424242424242"}""";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PaiementService paiementService;

    private static PaiementResponse paiement(Long id, String client) {
        return new PaiementResponse(id, 1L, client, BigDecimal.TEN, MoyenPaiement.PAYPAL,
                StatutPaiement.ACCEPTE, null, "TX-1", null, Instant.now());
    }

    @BeforeEach
    void setUp() {
        given(paiementService.payer(any())).willReturn(paiement(7L, "client1"));
        given(paiementService.rechercher(any(), any())).willReturn(List.of(paiement(1L, "client1")));
        given(paiementService.trouverParId(1L)).willReturn(paiement(1L, "client1"));
    }

    /** Simule une requête passée par Kong : en-têtes d'identité + secret de la gateway. */
    private static RequestPostProcessor utilisateur(String username, String role) {
        return request -> {
            request.addHeader(GatewayHeaders.USER_ID, "id-" + username);
            request.addHeader(GatewayHeaders.USER_NAME, username);
            request.addHeader(GatewayHeaders.USER_ROLES, role);
            request.addHeader(GatewayHeaders.GATEWAY_SECRET, "dev-gateway-secret-change-me");
            return request;
        };
    }

    @Test
    void sansEnTetesDeLaGateway_401() throws Exception {
        mockMvc.perform(get("/api/paiements")).andExpect(status().isUnauthorized());
    }

    @Test
    void enTetesForgesSansSecret_401() throws Exception {
        mockMvc.perform(get("/api/paiements")
                        .header(GatewayHeaders.USER_NAME, "admin")
                        .header(GatewayHeaders.USER_ROLES, "ADMIN"))
                .andExpect(status().isUnauthorized());
    }

    // ---------- GET /api/paiements ----------

    @Test
    void admin_listeTousLesPaiements_200() throws Exception {
        mockMvc.perform(get("/api/paiements").param("commandeId", "1").with(utilisateur("admin", "ADMIN")))
                .andExpect(status().isOk());
    }

    @Test
    void client_listeSesPaiements_200() throws Exception {
        mockMvc.perform(get("/api/paiements").param("clientUsername", "client1").with(utilisateur("client1", "CLIENT")))
                .andExpect(status().isOk());
    }

    @Test
    void client_sansFiltre_403() throws Exception {
        mockMvc.perform(get("/api/paiements").with(utilisateur("client1", "CLIENT")))
                .andExpect(status().isForbidden());
    }

    @Test
    void client_filtreSurUnAutreClient_403() throws Exception {
        mockMvc.perform(get("/api/paiements").param("clientUsername", "client2").with(utilisateur("client1", "CLIENT")))
                .andExpect(status().isForbidden());
    }

    @Test
    void service_neListePas_403() throws Exception {
        mockMvc.perform(get("/api/paiements").with(utilisateur("service-account-paiement-service", "SERVICE")))
                .andExpect(status().isForbidden());
    }

    // ---------- POST /api/paiements ----------

    @Test
    void client_paie_201() throws Exception {
        mockMvc.perform(post("/api/paiements").with(utilisateur("client1", "CLIENT"))
                        .contentType(MediaType.APPLICATION_JSON).content(PAIEMENT_JSON))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/api/paiements/7"));
    }

    @Test
    void admin_nePaiePas_403() throws Exception {
        mockMvc.perform(post("/api/paiements").with(utilisateur("admin", "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(PAIEMENT_JSON))
                .andExpect(status().isForbidden());
    }

    @Test
    void carteSansNumero_400() throws Exception {
        mockMvc.perform(post("/api/paiements").with(utilisateur("client1", "CLIENT"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"commandeId\":1,\"moyen\":\"CARTE\"}"))
                .andExpect(status().isBadRequest());
    }

    // ---------- GET /api/paiements/{id} ----------

    @Test
    void client_voitSonPaiement_200() throws Exception {
        mockMvc.perform(get("/api/paiements/1").with(utilisateur("client1", "CLIENT")))
                .andExpect(status().isOk());
    }

    @Test
    void client_neVoitPasLePaiementDunAutre_403() throws Exception {
        mockMvc.perform(get("/api/paiements/1").with(utilisateur("client2", "CLIENT")))
                .andExpect(status().isForbidden());
    }

    @Test
    void admin_voitNimportQuelPaiement_200() throws Exception {
        mockMvc.perform(get("/api/paiements/1").with(utilisateur("admin", "ADMIN")))
                .andExpect(status().isOk());
    }
}

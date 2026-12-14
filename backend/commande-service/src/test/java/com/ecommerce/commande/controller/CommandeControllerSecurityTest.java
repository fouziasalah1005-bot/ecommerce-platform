package com.ecommerce.commande.controller;

import com.ecommerce.commande.dto.response.CommandeResponse;
import com.ecommerce.commande.entity.enums.StatutCommande;
import com.ecommerce.commande.security.CommandeSecurity;
import com.ecommerce.commande.security.GatewayHeaders;
import com.ecommerce.commande.security.SecurityConfig;
import com.ecommerce.commande.service.CommandeService;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Vérifie l'authentification par en-têtes Kong et les règles @PreAuthorize de /api/commandes. */
@WebMvcTest(CommandeController.class)
@Import({SecurityConfig.class, SimpleMeterRegistry.class})
class CommandeControllerSecurityTest {

    private static final String COMMANDE_JSON = """
            {"lignes":[{"produit":"Casque","quantite":1,"prixUnitaire":10.00}]}""";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MeterRegistry meterRegistry;

    @MockitoBean
    private CommandeService commandeService;

    @MockitoBean(name = "commandeSecurity")
    private CommandeSecurity commandeSecurity;

    @BeforeEach
    void setUp() {
        CommandeResponse commande = new CommandeResponse(1L, "client1", Instant.now(),
                StatutCommande.EN_ATTENTE_PAIEMENT, BigDecimal.TEN, List.of());
        given(commandeService.creer(any(), anyString())).willReturn(commande);
        given(commandeService.trouverParId(anyLong())).willReturn(commande);
        given(commandeService.modifierStatut(anyLong(), any())).willReturn(commande);
        given(commandeService.rechercher(any())).willReturn(List.of(commande));
    }

    private static final String SECRET = "dev-gateway-secret-change-me";

    /** Simule une requête passée par Kong : en-têtes d'identité + secret de la gateway. */
    private static RequestPostProcessor utilisateur(String username, String role) {
        return request -> {
            request.addHeader(GatewayHeaders.USER_ID, username);
            request.addHeader(GatewayHeaders.ROLE_ID, role);
            request.addHeader(GatewayHeaders.GATEWAY_SECRET, SECRET);
            return request;
        };
    }

    private static MockHttpServletRequestBuilder patchStatut(String statut) {
        return patch("/api/commandes/1").contentType(MediaType.APPLICATION_JSON)
                .content("{\"statut\":\"" + statut + "\"}");
    }

    // ---------- authentification ----------

    @Test
    void sansEnTetesDeLaGateway_401() throws Exception {
        mockMvc.perform(get("/api/commandes")).andExpect(status().isUnauthorized());
    }

    @Test
    void enTetesForgesSansSecret_401() throws Exception {
        mockMvc.perform(get("/api/commandes")
                        .header(GatewayHeaders.USER_ID, "admin")
                        .header(GatewayHeaders.ROLE_ID, "ADMIN"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void enTetesForgesAvecMauvaisSecret_401() throws Exception {
        mockMvc.perform(get("/api/commandes")
                        .header(GatewayHeaders.USER_ID, "admin")
                        .header(GatewayHeaders.ROLE_ID, "ADMIN")
                        .header(GatewayHeaders.GATEWAY_SECRET, "devine"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void plusieursRoles_sontTousPrisEnCompte() throws Exception {
        mockMvc.perform(get("/api/commandes").with(request -> {
                    request.addHeader(GatewayHeaders.USER_ID, "superviseur");
                    request.addHeader(GatewayHeaders.ROLE_ID, "CLIENT,ADMIN");
                    request.addHeader(GatewayHeaders.GATEWAY_SECRET, SECRET);
                    return request;
                }))
                .andExpect(status().isOk());
    }

    // ---------- GET /api/commandes ----------

    // ---------- métrique number_of_time_command_list ----------

    @Test
    void listeAccordee_incrementeLaMetrique_listeRefusee_non() throws Exception {
        double avant = meterRegistry.counter("number.of.time.command.list").count();

        mockMvc.perform(get("/api/commandes").with(utilisateur("admin", "ADMIN")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/commandes").param("clientId", "client1").with(utilisateur("client1", "CLIENT")))
                .andExpect(status().isOk());
        // Refusée par @PreAuthorize : la méthode ne s'exécute pas, rien n'est compté
        mockMvc.perform(get("/api/commandes").with(utilisateur("client1", "CLIENT")))
                .andExpect(status().isForbidden());

        assertThat(meterRegistry.counter("number.of.time.command.list").count()).isEqualTo(avant + 2);
    }

    @Test
    void admin_listeToutesLesCommandes_200() throws Exception {
        mockMvc.perform(get("/api/commandes").with(utilisateur("admin", "ADMIN")))
                .andExpect(status().isOk());
    }

    @Test
    void client_listeSesCommandes_200() throws Exception {
        mockMvc.perform(get("/api/commandes").param("clientId", "client1").with(utilisateur("client1", "CLIENT")))
                .andExpect(status().isOk());
    }

    @Test
    void client_sansFiltre_403() throws Exception {
        mockMvc.perform(get("/api/commandes").with(utilisateur("client1", "CLIENT")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.title").value("Accès refusé"));
    }

    @Test
    void client_filtreSurUnAutreClient_403() throws Exception {
        mockMvc.perform(get("/api/commandes").param("clientId", "client2").with(utilisateur("client1", "CLIENT")))
                .andExpect(status().isForbidden());
    }

    // ---------- POST /api/commandes ----------

    @Test
    void client_creeUneCommande_201() throws Exception {
        mockMvc.perform(post("/api/commandes").with(utilisateur("client1", "CLIENT"))
                        .contentType(MediaType.APPLICATION_JSON).content(COMMANDE_JSON))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/api/commandes/1"));
    }

    @Test
    void admin_neCreePasDeCommande_403() throws Exception {
        mockMvc.perform(post("/api/commandes").with(utilisateur("admin", "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(COMMANDE_JSON))
                .andExpect(status().isForbidden());
    }

    // ---------- GET /api/commandes/{id} ----------

    @Test
    void client_voitSaCommande_200() throws Exception {
        given(commandeSecurity.estProprietaire(eq(1L), any())).willReturn(true);
        mockMvc.perform(get("/api/commandes/1").with(utilisateur("client1", "CLIENT")))
                .andExpect(status().isOk());
    }

    @Test
    void client_neVoitPasLaCommandeDunAutre_403() throws Exception {
        given(commandeSecurity.estProprietaire(eq(1L), any())).willReturn(false);
        mockMvc.perform(get("/api/commandes/1").with(utilisateur("client2", "CLIENT")))
                .andExpect(status().isForbidden());
    }

    // ---------- PATCH /api/commandes/{id} ----------

    @Test
    void service_passeLaCommandeAPayee_200() throws Exception {
        mockMvc.perform(patchStatut("PAYEE").with(utilisateur("service-account-paiement-service", "SERVICE")))
                .andExpect(status().isOk());
    }

    @Test
    void service_neAnnulePas_403() throws Exception {
        mockMvc.perform(patchStatut("ANNULEE").with(utilisateur("service-account-paiement-service", "SERVICE")))
                .andExpect(status().isForbidden());
    }

    @Test
    void client_annuleSaCommande_200() throws Exception {
        given(commandeSecurity.estProprietaire(eq(1L), any())).willReturn(true);
        mockMvc.perform(patchStatut("ANNULEE").with(utilisateur("client1", "CLIENT")))
                .andExpect(status().isOk());
    }

    @Test
    void client_nAnnulePasLaCommandeDunAutre_403() throws Exception {
        given(commandeSecurity.estProprietaire(eq(1L), any())).willReturn(false);
        mockMvc.perform(patchStatut("ANNULEE").with(utilisateur("client2", "CLIENT")))
                .andExpect(status().isForbidden());
    }

    @Test
    void client_neMarquePasSaCommandePayee_403() throws Exception {
        given(commandeSecurity.estProprietaire(eq(1L), any())).willReturn(true);
        mockMvc.perform(patchStatut("PAYEE").with(utilisateur("client1", "CLIENT")))
                .andExpect(status().isForbidden());
    }

    @Test
    void admin_neModifiePasLeStatut_403() throws Exception {
        mockMvc.perform(patchStatut("ANNULEE").with(utilisateur("admin", "ADMIN")))
                .andExpect(status().isForbidden());
    }
}

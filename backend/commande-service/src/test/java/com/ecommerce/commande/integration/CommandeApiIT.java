package com.ecommerce.commande.integration;

import com.ecommerce.commande.entity.enums.StatutCommande;
import com.ecommerce.commande.repository.CommandeRepository;
import com.ecommerce.commande.security.GatewayHeaders;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Test d'intégration : l'application complète (filtres de sécurité, contrôleur, service, JPA)
 * sur un vrai Postgres lancé dans Docker par Testcontainers. Les requêtes portent les en-têtes
 * que Kong poserait (X_USER_ID, X_ROLE_ID, X-Gateway-Secret).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class CommandeApiIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    private static final String SECRET = "dev-gateway-secret-change-me";
    private static final String COMMANDE_JSON = """
            {"lignes":[{"produit":"Casque audio","quantite":2,"prixUnitaire":129.90},
                       {"produit":"Souris","quantite":1,"prixUnitaire":19.99}]}""";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CommandeRepository commandeRepository;

    @BeforeEach
    void viderLaBase() {
        commandeRepository.deleteAll();
    }

    /** Simule une requête passée par Kong. */
    private static RequestPostProcessor viaKong(String sub, String roles) {
        return request -> {
            request.addHeader(GatewayHeaders.USER_ID, sub);
            request.addHeader(GatewayHeaders.ROLE_ID, roles);
            request.addHeader(GatewayHeaders.GATEWAY_SECRET, SECRET);
            return request;
        };
    }

    private long creerCommande(String sub) throws Exception {
        String reponse = mockMvc.perform(post("/api/commandes").with(viaKong(sub, "CLIENT"))
                        .contentType(MediaType.APPLICATION_JSON).content(COMMANDE_JSON))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(reponse, "$.id")).longValue();
    }

    @Test
    void creation_enregistreLaCommandeEnBase_avecLeSubCommeProprietaire() throws Exception {
        mockMvc.perform(post("/api/commandes").with(viaKong("client-a", "CLIENT"))
                        .contentType(MediaType.APPLICATION_JSON).content(COMMANDE_JSON))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.clientId").value("client-a"))
                .andExpect(jsonPath("$.statut").value("EN_ATTENTE_PAIEMENT"))
                .andExpect(jsonPath("$.montantTotal").value(279.79))
                .andExpect(jsonPath("$.lignes", hasSize(2)));

        assertThat(commandeRepository.findAll())
                .singleElement()
                .satisfies(c -> assertThat(c.getClientId()).isEqualTo("client-a"));
    }

    @Test
    void client_neVoitQueSesCommandes_adminVoitTout() throws Exception {
        creerCommande("client-a");
        creerCommande("client-a");
        creerCommande("client-b");

        mockMvc.perform(get("/api/commandes").param("clientId", "client-a").with(viaKong("client-a", "CLIENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));
        mockMvc.perform(get("/api/commandes").param("clientId", "client-a").with(viaKong("client-b", "CLIENT")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/commandes").with(viaKong("admin", "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)));
    }

    @Test
    void commandeDUnAutreClient_403_commandeInexistante_404() throws Exception {
        long id = creerCommande("client-a");

        mockMvc.perform(get("/api/commandes/{id}", id).with(viaKong("client-a", "CLIENT")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/commandes/{id}", id).with(viaKong("client-b", "CLIENT")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/commandes/{id}", 999_999).with(viaKong("admin", "ADMIN")))
                .andExpect(status().isNotFound());
    }

    @Test
    void service_marqueLaCommandePayee_unSecondChangementDonne409() throws Exception {
        long id = creerCommande("client-a");

        mockMvc.perform(patch("/api/commandes/{id}", id).with(viaKong("service-paiement", "SERVICE"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"statut\":\"PAYEE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("PAYEE"));

        assertThat(commandeRepository.findById(id)).get()
                .satisfies(c -> assertThat(c.getStatut()).isEqualTo(StatutCommande.PAYEE));

        // Le propriétaire veut annuler une commande déjà payée : refus métier
        mockMvc.perform(patch("/api/commandes/{id}", id).with(viaKong("client-a", "CLIENT"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"statut\":\"ANNULEE\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void sansSecretDeLaGateway_401() throws Exception {
        mockMvc.perform(get("/api/commandes")
                        .header(GatewayHeaders.USER_ID, "admin")
                        .header(GatewayHeaders.ROLE_ID, "ADMIN"))
                .andExpect(status().isUnauthorized());
    }
}

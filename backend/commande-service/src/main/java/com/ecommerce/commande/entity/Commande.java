package com.ecommerce.commande.entity;

import com.ecommerce.commande.entity.enums.StatutCommande;
import com.ecommerce.commande.exception.BusinessRuleException;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Entity
@Table(name = "commandes")
public class Commande {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String clientUsername;

    @Column(nullable = false, updatable = false)
    private Instant dateCreation;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private StatutCommande statut;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal montantTotal = BigDecimal.ZERO;

    @OneToMany(mappedBy = "commande", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<LigneCommande> lignes = new ArrayList<>();

    protected Commande() {
        // requis par JPA
    }

    public Commande(String clientUsername) {
        this.clientUsername = clientUsername;
        this.dateCreation = Instant.now();
        this.statut = StatutCommande.EN_ATTENTE_PAIEMENT;
    }

    public void ajouterLigne(LigneCommande ligne) {
        ligne.rattacher(this);
        lignes.add(ligne);
        montantTotal = montantTotal.add(ligne.getSousTotal());
    }

    /** Seule une commande en attente de paiement peut changer de statut. */
    public void changerStatut(StatutCommande nouveauStatut) {
        if (statut != StatutCommande.EN_ATTENTE_PAIEMENT) {
            throw new BusinessRuleException(
                    "La commande %d est déjà %s : changement vers %s impossible".formatted(id, statut, nouveauStatut));
        }
        this.statut = nouveauStatut;
    }

    public Long getId() {
        return id;
    }

    public String getClientUsername() {
        return clientUsername;
    }

    public Instant getDateCreation() {
        return dateCreation;
    }

    public StatutCommande getStatut() {
        return statut;
    }

    public BigDecimal getMontantTotal() {
        return montantTotal;
    }

    public List<LigneCommande> getLignes() {
        return Collections.unmodifiableList(lignes);
    }
}

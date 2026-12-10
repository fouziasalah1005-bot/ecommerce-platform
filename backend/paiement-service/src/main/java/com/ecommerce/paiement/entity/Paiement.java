package com.ecommerce.paiement.entity;

import com.ecommerce.paiement.entity.enums.MoyenPaiement;
import com.ecommerce.paiement.entity.enums.StatutPaiement;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "paiements")
public class Paiement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long commandeId;

    @Column(nullable = false)
    private String clientUsername;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal montant;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MoyenPaiement moyen;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private StatutPaiement statut;

    /** Seuls les 4 derniers chiffres de la carte sont conservés. */
    private String carteMasquee;

    private String referenceTransaction;

    private String motifRefus;

    @Column(nullable = false, updatable = false)
    private Instant datePaiement;

    protected Paiement() {
        // requis par JPA
    }

    public Paiement(Long commandeId, String clientUsername, BigDecimal montant, MoyenPaiement moyen, String carteMasquee) {
        this.commandeId = commandeId;
        this.clientUsername = clientUsername;
        this.montant = montant;
        this.moyen = moyen;
        this.carteMasquee = carteMasquee;
        this.datePaiement = Instant.now();
    }

    public void accepter(String reference) {
        this.statut = StatutPaiement.ACCEPTE;
        this.referenceTransaction = reference;
    }

    public void refuser(String motif) {
        this.statut = StatutPaiement.REFUSE;
        this.motifRefus = motif;
    }

    public boolean estAccepte() {
        return statut == StatutPaiement.ACCEPTE;
    }

    public Long getId() {
        return id;
    }

    public Long getCommandeId() {
        return commandeId;
    }

    public String getClientUsername() {
        return clientUsername;
    }

    public BigDecimal getMontant() {
        return montant;
    }

    public MoyenPaiement getMoyen() {
        return moyen;
    }

    public StatutPaiement getStatut() {
        return statut;
    }

    public String getCarteMasquee() {
        return carteMasquee;
    }

    public String getReferenceTransaction() {
        return referenceTransaction;
    }

    public String getMotifRefus() {
        return motifRefus;
    }

    public Instant getDatePaiement() {
        return datePaiement;
    }
}

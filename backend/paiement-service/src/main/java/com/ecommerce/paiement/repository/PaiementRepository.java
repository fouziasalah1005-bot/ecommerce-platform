package com.ecommerce.paiement.repository;

import com.ecommerce.paiement.entity.Paiement;
import com.ecommerce.paiement.entity.enums.StatutPaiement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PaiementRepository extends JpaRepository<Paiement, Long> {

    /** Recherche avec filtres optionnels (null = pas de filtre). */
    @Query("""
            select p from Paiement p
            where (:clientUsername is null or p.clientUsername = :clientUsername)
              and (:commandeId is null or p.commandeId = :commandeId)
            order by p.datePaiement desc""")
    List<Paiement> rechercher(@Param("clientUsername") String clientUsername, @Param("commandeId") Long commandeId);

    boolean existsByCommandeIdAndStatut(Long commandeId, StatutPaiement statut);
}

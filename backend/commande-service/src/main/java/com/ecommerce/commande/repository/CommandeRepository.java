package com.ecommerce.commande.repository;

import com.ecommerce.commande.entity.Commande;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CommandeRepository extends JpaRepository<Commande, Long> {

    /** Recherche avec filtre optionnel sur le client (null = pas de filtre). */
    @EntityGraph(attributePaths = "lignes")
    @Query("""
            select c from Commande c
            where (:clientId is null or c.clientId = :clientId)
            order by c.dateCreation desc""")
    List<Commande> rechercher(@Param("clientId") String clientId);

    @EntityGraph(attributePaths = "lignes")
    Optional<Commande> findWithLignesById(Long id);

    @Query("select c.clientId from Commande c where c.id = :id")
    Optional<String> findClientIdById(@Param("id") Long id);
}

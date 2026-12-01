package br.com.washii.api.repository;

import br.com.washii.api.model.LavaJato;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface LavaJatoRepository extends JpaRepository<LavaJato, UUID> {

    @Query(value = """
            SELECT l.id_usuario AS id,
                   ST_Distance(
                       l.coordenadas::geography,
                       ST_SetSRID(ST_MakePoint(:longitude, :latitude), 4326)::geography
                   ) AS "distanciaMetros"
            FROM lava_jato l
            WHERE l.coordenadas IS NOT NULL
              AND ST_DWithin(
                  l.coordenadas::geography,
                  ST_SetSRID(ST_MakePoint(:longitude, :latitude), 4326)::geography,
                  :raioMetros
              )
            ORDER BY "distanciaMetros", l.id_usuario
            LIMIT :limite
            """, nativeQuery = true)
    List<LavaJatoProximidade> buscarIdsProximos(
            @Param("latitude") double latitude,
            @Param("longitude") double longitude,
            @Param("raioMetros") double raioMetros,
            @Param("limite") int limite
    );

    interface LavaJatoProximidade {
        UUID getId();
        Double getDistanciaMetros();
    }
}

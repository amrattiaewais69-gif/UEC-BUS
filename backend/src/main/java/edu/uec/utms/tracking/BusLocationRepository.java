package edu.uec.utms.tracking;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface BusLocationRepository extends JpaRepository<BusLocation, UUID> {

    @Query("""
            SELECT l FROM BusLocation l
            JOIN FETCH l.bus b LEFT JOIN FETCH l.trip t
            LEFT JOIN FETCH t.route LEFT JOIN FETCH t.driver
            """)
    List<BusLocation> findAllDetailed();
}

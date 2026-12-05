package cl.mesatech.catalogo_service.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import cl.mesatech.catalogo_service.entity.Prioridad;

public interface PrioridadRepository extends JpaRepository<Prioridad, Long> {

    Optional<Prioridad> findByNombreIgnoreCase(String nombre);
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select e from Prioridad e where e.id = :id")
    java.util.Optional<Prioridad> buscarParaActualizar(@org.springframework.data.repository.query.Param("id") Long id);
}

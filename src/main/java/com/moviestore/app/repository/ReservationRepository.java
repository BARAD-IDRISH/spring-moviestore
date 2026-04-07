package com.moviestore.app.repository;

import com.moviestore.app.model.Reservation;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {
  @EntityGraph(attributePaths = {"showtime", "showtime.movie", "showtime.cinema", "showtime.screen", "user"})
  List<Reservation> findByShowtimeId(Long showtimeId);

  @EntityGraph(attributePaths = {"showtime", "showtime.movie", "showtime.cinema", "showtime.screen", "user"})
  List<Reservation> findByShowtimeIdAndShowDate(Long showtimeId, LocalDate showDate);

  @EntityGraph(attributePaths = {"showtime", "showtime.movie", "showtime.cinema", "showtime.screen", "user"})
  List<Reservation> findByShowtimeIdAndShowDateAndPaidTrue(Long showtimeId, LocalDate showDate);

  @EntityGraph(attributePaths = {"showtime", "showtime.movie", "showtime.cinema", "showtime.screen", "user"})
  List<Reservation> findByShowtimeIdAndShowDateAndPaidTrueAndIdNot(Long showtimeId, LocalDate showDate, Long id);

  @EntityGraph(attributePaths = {"showtime", "showtime.movie", "showtime.cinema", "showtime.screen", "user"})
  List<Reservation> findByUserId(Long userId);

  @EntityGraph(attributePaths = {"showtime", "showtime.movie", "showtime.cinema", "showtime.screen", "user"})
  List<Reservation> findByUserIdAndPaidTrue(Long userId);

  @EntityGraph(attributePaths = {"showtime", "showtime.movie", "showtime.cinema", "showtime.screen", "user"})
  List<Reservation> findByUserIdAndPaidFalse(Long userId);

  @Override
  @EntityGraph(attributePaths = {"showtime", "showtime.movie", "showtime.cinema", "showtime.screen", "user"})
  List<Reservation> findAll();

  @EntityGraph(attributePaths = {"showtime", "showtime.movie", "showtime.cinema", "showtime.screen", "user"})
  Optional<Reservation> findWithDetailsById(Long id);

  @EntityGraph(attributePaths = {"showtime", "showtime.movie", "showtime.cinema", "showtime.screen", "user"})
  List<Reservation> findByShowtimeCinemaOwnerId(Long ownerId);

  @Transactional
  long deleteByShowtimeCinemaId(Long cinemaId);
}

package com.moviestore.app.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(uniqueConstraints = {
    @UniqueConstraint(name = "uk_showtime_screen_slot", columnNames = {"screen_id", "start_at", "start_date", "end_date"})
})
@Getter
@Setter
public class Showtime {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @NotNull
  @Column(nullable = false)
  private LocalTime startAt;

  @NotNull
  @Column(nullable = false)
  private LocalDate startDate;

  @NotNull
  @Column(nullable = false)
  private LocalDate endDate;

  @NotNull
  @Column(nullable = false)
  private Double ticketPrice;

  @Column
  private Double premiumTicketPrice;

  @Column
  private Double goldTicketPrice;

  @Column
  private Double silverTicketPrice;

  @ManyToOne(optional = false, fetch = FetchType.EAGER)
  @JoinColumn(name = "movie_id", nullable = false)
  private Movie movie;

  @ManyToOne(optional = false, fetch = FetchType.EAGER)
  @JoinColumn(name = "screen_id", nullable = false)
  private Screen screen;

  @ManyToOne(optional = false, fetch = FetchType.EAGER)
  @JoinColumn(name = "cinema_id", nullable = false)
  private Cinema cinema;

  @OneToMany(mappedBy = "showtime")
  private List<Reservation> reservations = new ArrayList<>();
}

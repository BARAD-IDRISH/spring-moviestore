package com.moviestore.app.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalTime;

@Entity
@Getter
@Setter
public class Reservation {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @NotNull
  @Column(nullable = false)
  private LocalDate showDate;

  // Legacy columns kept for schema compatibility in existing databases.
  @NotNull
  @Column(name = "date", nullable = false)
  private LocalDate legacyDate;

  @NotNull
  @Column(name = "start_at", nullable = false)
  private LocalTime legacyStartAt;

  @NotBlank
  @Column(nullable = false)
  private String seatLabels;

  @NotNull
  @Column(nullable = false)
  private Double ticketPrice;

  @NotNull
  @Column(nullable = false)
  private Double total;

  @ManyToOne(optional = false, fetch = FetchType.LAZY)
  @JoinColumn(name = "showtime_id", nullable = false)
  private Showtime showtime;

  @ManyToOne(optional = false, fetch = FetchType.LAZY)
  @JoinColumn(name = "user_id", nullable = false)
  private User user;

  // Legacy relation columns kept for schema compatibility in existing databases.
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "movie_id")
  private Movie legacyMovie;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "cinema_id")
  private Cinema legacyCinema;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "screen_id")
  private Screen legacyScreen;

  // Legacy columns kept for schema compatibility in existing databases.
  @Column(name = "username")
  private String legacyUsername;

  @Column(name = "phone")
  private String legacyPhone;

  @Column(nullable = false)
  private boolean checkin = false;

  @Column(nullable = false)
  private boolean paid = false;

  private String qrCodePath;
}

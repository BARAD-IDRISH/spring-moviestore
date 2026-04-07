package com.moviestore.app.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Entity
@Getter
@Setter
public class Screen {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @NotBlank
  @Column(nullable = false)
  private String name;

  @NotNull
  @Column(nullable = false)
  private Integer rowsCount;

  @NotNull
  @Column(nullable = false)
  private Integer colsCount;

  private String premiumSeats;

  private String goldSeats;

  private String silverSeats;

  @ManyToOne(optional = false, fetch = FetchType.LAZY)
  @JoinColumn(name = "cinema_id", nullable = false)
  private Cinema cinema;

  @OneToMany(mappedBy = "screen")
  private List<Showtime> showtimes = new ArrayList<>();
}

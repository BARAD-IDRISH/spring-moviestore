package com.moviestore.app.service;

import com.moviestore.app.model.Screen;
import com.moviestore.app.model.Showtime;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class SeatPricingService {

  public SeatTier resolveSeatTier(Screen screen, String seatLabel) {
    if (screen == null || seatLabel == null || seatLabel.isBlank()) {
      return SeatTier.STANDARD;
    }
    String normalizedSeatLabel = seatLabel.trim().toUpperCase();
    if (matchesDefinition(screen.getPremiumSeats(), normalizedSeatLabel)) {
      return SeatTier.PREMIUM;
    }
    if (matchesDefinition(screen.getGoldSeats(), normalizedSeatLabel)) {
      return SeatTier.GOLD;
    }
    if (matchesDefinition(screen.getSilverSeats(), normalizedSeatLabel)) {
      return SeatTier.SILVER;
    }
    return SeatTier.STANDARD;
  }

  public double resolveSeatPrice(Showtime showtime, String seatLabel) {
    return resolveSeatPrice(showtime, resolveSeatTier(showtime == null ? null : showtime.getScreen(), seatLabel));
  }

  public double resolveSeatPrice(Showtime showtime, SeatTier seatTier) {
    if (showtime == null) {
      return 0.0;
    }
    Double standardPrice = showtime.getTicketPrice();
    if (standardPrice == null) {
      standardPrice = 0.0;
    }
    return switch (seatTier) {
      case PREMIUM -> showtime.getPremiumTicketPrice() != null ? showtime.getPremiumTicketPrice() : standardPrice;
      case GOLD -> showtime.getGoldTicketPrice() != null ? showtime.getGoldTicketPrice() : standardPrice;
      case SILVER -> showtime.getSilverTicketPrice() != null ? showtime.getSilverTicketPrice() : standardPrice;
      case STANDARD -> standardPrice;
    };
  }

  public double calculateTotal(Showtime showtime, List<String> seatLabels) {
    if (seatLabels == null || seatLabels.isEmpty()) {
      return 0.0;
    }
    return seatLabels.stream()
        .mapToDouble(seatLabel -> resolveSeatPrice(showtime, seatLabel))
        .sum();
  }

  private boolean matchesDefinition(String definition, String seatLabel) {
    if (definition == null || definition.isBlank()) {
      return false;
    }
    for (String part : definition.split(",")) {
      if (matchesToken(part.trim().toUpperCase(), seatLabel)) {
        return true;
      }
    }
    return false;
  }

  private boolean matchesToken(String token, String seatLabel) {
    if (token.isBlank()) {
      return false;
    }

    if (token.matches("[A-Z]")) {
      return seatLabel.startsWith(token);
    }
    if (token.matches("[A-Z]-[A-Z]")) {
      char startRow = token.charAt(0);
      char endRow = token.charAt(2);
      char seatRow = seatLabel.charAt(0);
      return seatRow >= startRow && seatRow <= endRow;
    }
    if (token.matches("[A-Z]\\d+")) {
      return seatLabel.equals(token);
    }
    if (token.matches("[A-Z]\\d+-[A-Z]\\d+")) {
      String[] bounds = token.split("-");
      String start = bounds[0];
      String end = bounds[1];
      char startRow = start.charAt(0);
      char endRow = end.charAt(0);
      int startSeat = Integer.parseInt(start.substring(1));
      int endSeat = Integer.parseInt(end.substring(1));
      char seatRow = seatLabel.charAt(0);
      int seatNumber = Integer.parseInt(seatLabel.substring(1));

      if (startRow == endRow) {
        return seatRow == startRow && seatNumber >= startSeat && seatNumber <= endSeat;
      }

      return seatRow >= startRow && seatRow <= endRow;
    }
    return false;
  }

  public enum SeatTier {
    PREMIUM("Premium"),
    GOLD("Gold"),
    SILVER("Silver"),
    STANDARD("Standard");

    private final String label;

    SeatTier(String label) {
      this.label = label;
    }

    public String getLabel() {
      return label;
    }
  }
}

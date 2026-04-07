package com.moviestore.app.config;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.ui.Model;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@ControllerAdvice
public class GlobalExceptionHandler {

  @ExceptionHandler({
      MethodArgumentTypeMismatchException.class,
      MissingServletRequestParameterException.class
  })
  public String handleBadRouteInput(HttpServletRequest request, Model model) {
    String uri = request.getRequestURI();
    model.addAttribute("routeError", "The requested page or parameters are invalid.");

    if (uri.startsWith("/admin")) {
      return "redirect:/admin/dashboard?error=invalidRoute";
    }
    if (uri.startsWith("/payment")) {
      return "redirect:/mydashboard?paymentError=invalidRoute";
    }
    if (uri.startsWith("/reservations")) {
      return "redirect:/mydashboard?inviteError=invalidRoute";
    }
    if (uri.startsWith("/book")) {
      return "redirect:/?bookingError=invalidRoute";
    }
    return "redirect:/?routeError=invalidRoute";
  }

  @ExceptionHandler(NoResourceFoundException.class)
  public String handleMissingRoute(HttpServletRequest request) {
    String uri = request.getRequestURI();

    if (uri.startsWith("/admin")) {
      return "redirect:/admin/dashboard?error=routeNotFound";
    }
    if (uri.startsWith("/payment")) {
      return "redirect:/mydashboard?paymentError=routeNotFound";
    }
    if (uri.startsWith("/reservations")) {
      return "redirect:/mydashboard?inviteError=routeNotFound";
    }
    if (uri.startsWith("/book")) {
      return "redirect:/?bookingError=routeNotFound";
    }
    return "redirect:/?routeError=routeNotFound";
  }

  @ExceptionHandler({DataIntegrityViolationException.class, Exception.class})
  public String handleMovieDeleteFailure(HttpServletRequest request, Exception ex) throws Exception {
    String uri = request.getRequestURI();
    if (uri != null && uri.matches("^/admin/movies/\\d+/delete$")) {
      return "redirect:/admin/movies?error=movieDeleteFailed";
    }
    throw ex;
  }
}

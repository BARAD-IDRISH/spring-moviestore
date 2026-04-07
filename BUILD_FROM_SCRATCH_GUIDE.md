# 🚀 Spring Boot Movie Store: A Complete "From Scratch" Guide

Welcome to the **Movie Store Application** project! This document contains **everything** you need to know to build this exact type of project from scratch, even if you have no prior knowledge. 

By following this guide, you will learn how to set up a Spring Boot web application with a MySQL database, user authentication (Security), email service, and a complete UI using Thymeleaf.

---

## 🛠️ Step 1: Initialize the Project 
The foundation of any Spring Boot application starts at [Spring Initializr](https://start.spring.io/).

1. **Project:** Maven
2. **Language:** Java
3. **Spring Boot:** 3.3.2 (or latest stable)
4. **Project Metadata:**
   - Group: `com.moviestore`
   - Artifact: `moviestore-thymeleaf`
   - Packaging: `Jar`
   - Java: `21`
5. **Add Dependencies** (The building blocks of our app):
   - **Spring Web** (For creating web endpoints and REST APIs)
   - **Thymeleaf** (For rendering dynamic HTML templates)
   - **Spring Data JPA** (For interacting with the database using Java objects)
   - **Spring Security** (For login, registration, and role-based access control)
   - **Validation** (To validate user input formats)
   - **Java Mail Sender** (To send emails like ticket confirmations)
   - **MySQL Driver** (Connect to MySQL database)
   - **Lombok** (Generates boilerplate code like Getters and Setters automatically)

Click **GENERATE**, download the ZIP, extract it, and open it in your favorite IDE (IntelliJ IDEA, Eclipse, or VS Code).

---

## 🏗️ Step 2: Project Architecture
A modern Java Spring application is broken down into specific layers to keep the code clean and organized.

Here is what your folders (Packages) will look like under `src/main/java/com/moviestore/app`:
- **`/model`**: Contains Java classes that represent database tables (e.g., `User`, `Movie`).
- **`/repository`**: Interfaces used to talk to the database (Save, Delete, Find).
- **`/service`**: Business logic. This is where the magic (like calculating ticket prices) happens.
- **`/controller`**: Handles HTTP requests (`GET`, `POST`) and connects the UI with the backend logic.
- **`/dto`**: Data Transfer Objects used to move data from UI forms to controllers securely.
- **`/config`**: Configuration files (like telling Spring Security who can access what).

Your frontend files go into `src/main/resources`:
- **`/templates`**: This is where your `.html` files (Thymeleaf pages) live.
- **`/static`**: All CSS, JS, and Images.
- **`application.properties`**: Main configuration file for ports, DB URLs, etc.

---

## ⚙️ Step 3: Database Configuration (`application.properties`)
Before writing code, tell Spring Boot how to speak to your MySQL database. 

Create a database in MySQL called `moviestore`. Then open `src/main/resources/application.properties` and add:

```properties
# MySQL DB Connection
spring.datasource.url=jdbc:mysql://localhost:3306/moviestore?allowPublicKeyRetrieval=true&useSSL=false
spring.datasource.username=root
spring.datasource.password=your_mysql_password
spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver

# JPA & Hibernate (Auto-creates tables)
spring.jpa.hibernate.ddl-auto=update
spring.jpa.show-sql=false

# App Server Port
server.port=8080
```

---

## 💾 Step 4: Create the Database Models (Entities)
Let's create a table for our `Movie`s. Instead of writing SQL, we use Java + JPA. 

Create a class `Movie.java` in the `/model` package:

```java
package com.moviestore.app.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDate;

@Entity // Tells DB this is a Table
@Getter
@Setter // Lombok auto-generates getTitle(), setTitle() etc.
public class Movie {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id; // Auto-incrementing Primary Key

    @Column(nullable = false)
    private String title;

    private String genre;
    private String formatType;
    private String director;
    private Integer duration;
    
    // Spring creates a column for release_date automatically
    private LocalDate releaseDate; 
}
```

*When you run the app, Hibernate automatically translates this into a `CREATE TABLE movie (...)` query.*

---

## 🗄️ Step 5: Repositories (The Data Access Layer)
To fetch, save, or delete movies, you don't write complex SQL. Instead, you create an interface extending `JpaRepository`.

Create `MovieRepository.java` in `/repository`:

```java
package com.moviestore.app.repository;

import com.moviestore.app.model.Movie;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface MovieRepository extends JpaRepository<Movie, Long> {
    // Basic CRUD (Save, FindAll, FindById, Delete) are already built-in!
    
    // You can write custom queries just by naming methods correctly!
    Movie findByTitle(String title); 
}
```

---

## 🧠 Step 6: Services (The Business Logic Layer)
Never put heavy logic in your controllers. Put it in your Services. 

Create `MovieService.java` in `/service`:

```java
package com.moviestore.app.service;

import com.moviestore.app.model.Movie;
import com.moviestore.app.repository.MovieRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
public class MovieService {

    @Autowired
    private MovieRepository movieRepository;

    public List<Movie> getAllMovies() {
        return movieRepository.findAll();
    }

    public void saveMovie(Movie movie) {
        movieRepository.save(movie);
    }
}
```

---

## 🌐 Step 7: Controllers (Handling Web Traffic)
Controllers act as the bridge between the browser (UI) and your backend (Services).

Create `PublicController.java` in `/controller`:

```java
package com.moviestore.app.controller;

import com.moviestore.app.service.MovieService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class PublicController {

    @Autowired
    private MovieService movieService;

    @GetMapping("/") // When user visits 'http://localhost:8080/'
    public String showHomePage(Model model) {
        // 1. Fetch movies from Service
        // 2. Add them to the "Model" (so the HTML page can use it)
        model.addAttribute("movies", movieService.getAllMovies());
        
        // 3. Return the name of the Thymeleaf HTML file (index.html)
        return "index"; 
    }
}
```

---

## 🎨 Step 8: The Frontend (Thymeleaf Templates)
Instead of a static HTML file, we use Thymeleaf, which allows us to embed Java data straight into HTML.

Create `index.html` inside `src/main/resources/templates/`:

```html
<!DOCTYPE html>
<html xmlns:th="http://www.thymeleaf.org">
<head>
    <title>Awesome Movie Store</title>
</head>
<body>
    <h1>Welcome to the Cinema!</h1>

    <!-- 'th:each' acts as a Java Foreach Loop right in HTML -->
    <div th:each="movie : ${movies}">
        <h2 th:text="${movie.title}">Movie Title Placeholder</h2>
        <p>Genre: <span th:text="${movie.genre}">Genre Placeholder</span></p>
        <p>Directed By: <span th:text="${movie.director}">Director</span></p>
    </div>

</body>
</html>
```

---

## 🛡️ Step 9: Security (Login & Registration)
Spring Security is used to protect your pages (e.g., only Admin can add a new movie).
You create a configuration class annotated with `@Configuration` and `@EnableWebSecurity` that defines a `SecurityFilterChain`.

```java
// Example pseudo-config
http.authorizeHttpRequests(auth -> auth
    .requestMatchers("/", "/register", "/css/**").permitAll() // Open to everyone
    .requestMatchers("/admin/**").hasRole("ADMIN") // Only Admins
    .anyRequest().authenticated() // Must be logged in for everything else
)
.formLogin(form -> form.loginPage("/login").permitAll());
```

---

## 🏁 Step 10: Run Your Application
Locate the main class `MovieStoreApplication.java`. Run it.
Open your browser and navigate to `http://localhost:8080/`. You will see your data magically appear!

### Summary of Workflow for a New Feature:
Whenever you want to build a new feature (like "Buying a Ticket"):
1. Create a `Ticket` **Model** to define what a ticket is.
2. Create a `TicketRepository` to save the ticket to the database.
3. Create a `TicketService` to handle the logic (Is the seat available? What's the price?).
4. Create a `TicketController` to handle user forms clicking "Buy!"
5. Create a `buy-ticket.html` **View** so the user has buttons to click.

That's it! You've successfully learned the exact MVC structure upon which this entire Movie Store application is built.

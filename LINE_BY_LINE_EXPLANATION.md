# 📖 Line-by-Line Guide to the Spring Boot Movie Store

This document goes through the **essential files** of this project line by line. If you are a new student, reading this will explain exactly what every single line of code is doing in a Spring Boot application so you can build one from scratch.

---

## 1. The Configuration: `application.properties`
Located in `src/main/resources/application.properties`. This tells Spring Boot how to behave.

```properties
# spring.datasource.url: This tells the application WHERE the database is located.
# jdbc:mysql:// means it's a MySQL database. localhost:3306 is the local machine. moviestore is the database name.
spring.datasource.url=jdbc:mysql://${DB_HOST:localhost}:${DB_PORT:3306}/${DB_NAME:moviestore}?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC

# spring.datasource.username & password: The credentials to log in to the MySQL database.
spring.datasource.username=${DB_USERNAME:root}
spring.datasource.password=${DB_PASSWORD:12345}

# spring.datasource.driver-class-name: The Java library used to talk to MySQL.
spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver

# spring.jpa.hibernate.ddl-auto=update: THIS IS CRUCIAL! It tells Hibernate (the database mapper)
# to automatically create or update database tables based on your Java code. You don't need to write SQL CREATE TABLE scripts!
spring.jpa.hibernate.ddl-auto=update

# spring.jpa.show-sql=false: If true, it prints every SQL query to the console (good for debugging).
spring.jpa.show-sql=false

# server.port=8080: This tells the embedded Tomcat server to run the website on http://localhost:8080
server.port=8080
```

---

## 2. Main Entry Point: `MovieStoreApplication.java`
Located in `src/main/java/com/moviestore/app/MovieStoreApplication.java`. This is where the app starts.

```java
// package defines the folder structure so Java knows where to find this file.
package com.moviestore.app;

// Imports bring in code from Spring Boot libraries.
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

// @SpringBootApplication is an annotation. It's a shortcut that tells Spring Boot:
// 1. This is a Spring Boot app.
// 2. Automatically configure things based on dependencies in pom.xml.
// 3. Scan the "com.moviestore.app" folder for other components (like Controllers and Services).
@SpringBootApplication
public class MovieStoreApplication {

    // public static void main is the standard starting point of ANY Java program.
    public static void main(String[] args) {
        
        // SpringApplication.run() boots up the entire Spring framework, starts the web server (Tomcat),
        // and keeps the application running so it can listen for web requests.
        SpringApplication.run(MovieStoreApplication.class, args);
    }
}
```

---

## 3. The Database Map: A `Model` (e.g., `Movie.java`)
Located in `model/Movie.java`. This maps a Java class to a MySQL table.

```java
package com.moviestore.app.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

// @Entity tells Spring/Hibernate: "Create a database table for this class."
@Entity
// @Getter and @Setter are from the "Lombok" library. They automatically generate hidden
// getTitle(), setTitle(), getId() methods so we don't have to type them manually.
@Getter
@Setter
public class Movie {

    // @Id marks this field as the Primary Key in the database table (unique identifier).
    @Id
    // @GeneratedValue tells the database to automatically generate a new ID (e.g., 1, 2, 3) for every new movie.
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // @Column(nullable = false) means this field is REQUIRED. The database will throw an error if this is empty.
    @Column(nullable = false)
    private String title;

    // A normal field. Will map to a "varchar" column in the database.
    private String genre;
}
```

---

## 4. The Database Queries: `Repository` (e.g., `MovieRepository.java`)
Located in `repository/MovieRepository.java`. This performs SQL queries using Java.

```java
package com.moviestore.app.repository;

import com.moviestore.app.model.Movie;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

// @Repository tells Spring this is a Database Access class.
@Repository
// We create an interface that "extends" JpaRepository. 
// JpaRepository<Movie, Long> means: "Manage the 'Movie' table, and its Primary Key is a 'Long'."
// By doing this magically gives us methods like save(), findAll(), findById(), delete() WITHOUT writing any code!
public interface MovieRepository extends JpaRepository<Movie, Long> {
}
```

---

## 5. The Logic: `Service` (e.g., `MovieService.java`)
Located in `service/MovieService.java`. We put rules or calculations here.

```java
package com.moviestore.app.service;

import com.moviestore.app.model.Movie;
import com.moviestore.app.repository.MovieRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import java.util.List;

// @Service tells Spring this class handles business logic.
@Service
public class MovieService {

    // @Autowired tells Spring: "Find the MovieRepository I created and inject it here so I can use it." 
    // This is called "Dependency Injection".
    @Autowired
    private MovieRepository movieRepository;

    // A method to get all movies.
    public List<Movie> getAllMovies() {
        // We use the repository's built-in findAll() method to run an SQL "SELECT * FROM movie"
        return movieRepository.findAll();
    }
}
```

---

## 6. The Web Traffic Cop: `Controller` (e.g., `PublicController.java`)
Located in `controller/PublicController.java`. It connects URLs to your Java code.

```java
package com.moviestore.app.controller;

import com.moviestore.app.service.MovieService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

// @Controller tells Spring this class handles Web HTTP Requests and returns HTML pages.
@Controller
public class PublicController {

    // Inject the service so we can ask for data.
    @Autowired
    private MovieService movieService;

    // @GetMapping("/") means this method runs when the user goes to "http://localhost:8080/" in their browser.
    @GetMapping("/")
    // "Model" is a Spring object used to pass data from Java to the HTML page.
    public String showHomePage(Model model) {
        
        // We get all movies from the database using our service, and add them to the "model".
        // We name this data "movies".
        model.addAttribute("movies", movieService.getAllMovies());
        
        // "return 'index';" tells Spring to go to src/main/resources/templates/ and find the file "index.html" to show to the user.
        return "index"; 
    }
}
```

---

## 7. The Frontend User Interface: `Thymeleaf HTML` (e.g., `index.html`)
Located in `src/main/resources/templates/index.html`. 

```html
<!-- Standard HTML document declaration -->
<!DOCTYPE html>
<!-- xmlns:th="http://www.thymeleaf.org" enables "Thymeleaf", making this file dynamic via Spring -->
<html xmlns:th="http://www.thymeleaf.org">
<head>
    <title>Awesome Movie Store</title>
</head>
<body>
    <h1>Welcome to the Cinema!</h1>

    <!-- th:each acts like a "for loop". It says: "For every 'movie' inside the 'movies' list we passed from the Controller, create a <div>." -->
    <div th:each="movie : ${movies}">
        
        <!-- th:text replaces the text inside the tag with the value of "movie.title" -->
        <h2 th:text="${movie.title}">Temporary Title Placeholder</h2>
        
        <!-- It will do this for every movie, dynamically rendering the whole webpage! -->
        <p>Genre: <span th:text="${movie.genre}">Temporary Genre</span></p>
    </div>

</body>
</html>
```

## Summary for the Student
If you read the above sections in order, you have seen the exact life cycle of a web request:
1. User goes to **`http://localhost:8080/`**.
2. Tomcat server receives the request in **`MovieStoreApplication`**.
3. It routes it to the **`@GetMapping("/")`** inside the **`Controller`**.
4. The Controller asks the **`Service`** for data.
5. The Service asks the **`Repository`** for data.
6. The Repository looks at the **`Model`** to know the table structure, connects to MySQL via settings in **`application.properties`**, runs the SQL, and returns a List of Movie objects.
7. The Controller receives the data, packages it in a `Model`, and passes it to an **`HTML template`**.
8. **Thymeleaf** injects the properties of the Java objects into the HTML code in loops.
9. Spring returns the final HTML to the user's browser.

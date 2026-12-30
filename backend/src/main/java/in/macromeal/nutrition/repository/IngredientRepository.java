package in.macromeal.nutrition.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface IngredientRepository extends JpaRepository<Ingredient, Long> {
    Optional<Ingredient> findBySlug(String slug);
    List<Ingredient> findAllByOrderByName();
}

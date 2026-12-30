package in.macromeal.catalog.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface FlexOptionRepository extends JpaRepository<FlexOption, Long> {
    Optional<FlexOption> findByRecipeId(long recipeId);
}

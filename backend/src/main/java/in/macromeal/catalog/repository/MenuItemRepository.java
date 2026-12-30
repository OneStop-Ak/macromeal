package in.macromeal.catalog.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MenuItemRepository extends JpaRepository<MenuItem, Long> {
    List<MenuItem> findAllByOrderBySortOrderAscIdAsc();
    Optional<MenuItem> findByRecipeId(long recipeId);
}

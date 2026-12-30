package in.macromeal.nutrition.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface RecipeRepository extends JpaRepository<Recipe, Long> {

    Optional<Recipe> findBySlug(String slug);

    List<Recipe> findAllByOrderByName();

    /** The recipe itself plus every component beneath it. */
    @Query(nativeQuery = true, value = """
            with recursive tree (id) as (
                select cast(:recipeId as bigint)
                union
                select ri.component_recipe_id from recipe_item ri join tree t on ri.recipe_id = t.id
                 where ri.component_recipe_id is not null)
            select id from tree""")
    List<Long> treeIds(long recipeId);

    /** Every recipe that uses this one, directly or through another component. */
    @Query(nativeQuery = true, value = """
            with recursive up (id) as (
                select ri.recipe_id from recipe_item ri where ri.component_recipe_id = :recipeId
                union
                select ri.recipe_id from recipe_item ri join up u on ri.component_recipe_id = u.id)
            select id from up""")
    List<Long> dependentsOfRecipe(long recipeId);

    @Query(nativeQuery = true, value = "select recipe_id from recipes_depending_on_ingredient(:ingredientId)")
    List<Long> dependentsOfIngredient(long ingredientId);

    @Query(nativeQuery = true, value = """
            select r.id from recipe r left join recipe_nutrition n on n.recipe_id = r.id
             where n.recipe_id is null or n.is_stale""")
    List<Long> needingComputation();
}

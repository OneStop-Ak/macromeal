package in.macromeal.architecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.library.Architectures.layeredArchitecture;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

/**
 * The rules that keep this a <em>modular</em> monolith rather than a big ball of
 * mud with packages.
 *
 * <p>A monolith is only cheap to split later if the seams are real. These tests
 * are the seams: each module may call another module's {@code api} package and
 * nothing else, so when one of them has to become its own service, the work is
 * swapping an in-process call for a remote one — not untangling a graph.
 *
 * <p>If a rule here starts getting in the way, that is the signal to discuss the
 * boundary, not to delete the rule.
 */
@AnalyzeClasses(
        packages = "in.macromeal",
        importOptions = ImportOption.DoNotIncludeTests.class)
class ModuleBoundaryTest {

    /** No module may reach into another module's internals. */
    @ArchTest
    static final ArchRule modules_only_talk_through_their_api_package =
            slices()
                    .matching("in.macromeal.(*)..")
                    .namingSlices("$1")
                    .should().notDependOnEachOther()
                    .ignoreDependency(
                            com.tngtech.archunit.base.DescribedPredicate.alwaysTrue(),
                            com.tngtech.archunit.core.domain.JavaClass.Predicates
                                    .resideInAnyPackage("in.macromeal.common..",
                                                        "in.macromeal..api.."))
                    .because("a module may use another module's api package and the shared "
                             + "common package; anything deeper is a boundary violation");

    /** No cycles between modules, whatever the direction. */
    @ArchTest
    static final ArchRule modules_are_acyclic =
            slices()
                    .matching("in.macromeal.(*)..")
                    .namingSlices("$1")
                    .should().beFreeOfCycles();

    /**
     * Within a module, dependencies point inward: web -> service -> repository.
     * {@code api} is the module's published contract (interfaces, records and
     * events). Services implement it, and other modules' services call it.
     */
    @ArchTest
    static final ArchRule layers_point_inward =
            layeredArchitecture().consideringOnlyDependenciesInLayers()
                    .withOptionalLayers(true)
                    .layer("Web").definedBy("in.macromeal..web..")
                    .layer("Api").definedBy("in.macromeal..api..")
                    .layer("Service").definedBy("in.macromeal..service..")
                    .layer("Repository").definedBy("in.macromeal..repository..")
                    .layer("Domain").definedBy("in.macromeal..domain..")
                    .whereLayer("Web").mayNotBeAccessedByAnyLayer()
                    .whereLayer("Api").mayOnlyBeAccessedByLayers("Web", "Service", "Repository")
                    .whereLayer("Service").mayOnlyBeAccessedByLayers("Web")
                    .whereLayer("Repository").mayOnlyBeAccessedByLayers("Service");

    /**
     * The calculator must stay free of framework and persistence imports. That
     * is what lets it be unit tested with no container and no database — the
     * property that keeps the engine's test suite fast enough to actually run.
     */
    @ArchTest
    static final ArchRule nutrition_domain_stays_pure =
            com.tngtech.archunit.lang.syntax.ArchRuleDefinition
                    .noClasses().that().resideInAPackage("in.macromeal.nutrition.domain..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage("org.springframework..", "jakarta.persistence..",
                                        "org.hibernate..", "..repository..")
                    .because("the nutrition engine is pure domain logic: no Spring, no JPA, "
                             + "no clock. Keep it testable without a container.");
}

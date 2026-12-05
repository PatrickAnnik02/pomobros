package dev.pomobros;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaMethodCall;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * Architecture rules of the light hexagonal architecture (ADR 0007) and of time as a dependency (SPEC §7.2).
 *
 * <p>The domain, application and infrastructure packages do not exist yet, so the rules about them allow an empty
 * selection for now. Once the first classes exist, remove {@code allowEmptyShould} so that a typo in a package pattern
 * cannot silently disable a rule.
 */
@AnalyzeClasses(packages = "dev.pomobros", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule domainIsPlainJava = noClasses()
            .that()
            .resideInAPackage("..domain..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage("org.springframework..", "com.fasterxml.jackson..", "tools.jackson..", "jakarta..")
            .because("the domain is plain Java, without Spring, Jackson or I/O (ADR 0007)")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule sharedDoesNotDependOnSpring = noClasses()
            .that()
            .resideInAPackage("dev.pomobros.shared..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("org.springframework..")
            .because("shared holds ids, errors and utilities without Spring (SPEC §2)")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule layersPointInwards = layeredArchitecture()
            .consideringOnlyDependenciesInLayers()
            .withOptionalLayers(true)
            .layer("Domain")
            .definedBy("..domain..")
            .layer("Application")
            .definedBy("..application..")
            .layer("Infrastructure")
            .definedBy("..infrastructure..")
            .whereLayer("Infrastructure")
            .mayNotBeAccessedByAnyLayer()
            .whereLayer("Application")
            .mayOnlyBeAccessedByLayers("Infrastructure")
            .whereLayer("Domain")
            .mayOnlyBeAccessedByLayers("Application", "Infrastructure")
            .because("dependencies point inwards: infrastructure -> application -> domain (ADR 0007)");

    @ArchTest
    static final ArchRule onlyInfrastructureReadsTheSystemClock = noClasses()
            .that()
            .resideOutsideOfPackage("..infrastructure..")
            .should()
            .callMethodWhere(readsTheSystemClock())
            .because("time is a dependency: inject java.time.InstantSource (SPEC §7.2)")
            .allowEmptyShould(true);

    private static DescribedPredicate<JavaMethodCall> readsTheSystemClock() {
        return DescribedPredicate.describe("read the system clock", call -> {
            String owner = call.getTargetOwner().getName();
            String method = call.getName();
            return (owner.startsWith("java.time.") && method.equals("now"))
                    || (owner.equals("java.time.Clock") && method.startsWith("system"))
                    || (owner.equals("java.time.InstantSource") && method.equals("system"))
                    || (owner.equals("java.lang.System")
                            && (method.equals("currentTimeMillis") || method.equals("nanoTime")));
        });
    }
}

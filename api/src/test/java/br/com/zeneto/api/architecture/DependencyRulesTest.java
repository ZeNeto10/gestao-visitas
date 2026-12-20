package br.com.zeneto.api.architecture;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.assignableTo;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideOutsideOfPackages;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.repository.Repository;
import org.springframework.web.bind.annotation.RestController;

/** Direção das dependências entre camadas e funcionalidades (ADR 0002). */
class DependencyRulesTest {

    private static final String BASE = "br.com.zeneto.api";

    private static final JavaClasses PRODUCTION_CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages(BASE);

    /** Definidas por exclusão, para que uma funcionalidade nova já nasça coberta. */
    private static final DescribedPredicate<JavaClass> FEATURES = resideInAPackage(BASE + ".*..")
            .and(resideOutsideOfPackages(BASE + ".shared..", BASE + ".config.."))
            .as("funcionalidades");

    @Test
    void shouldNotAccessRepositoriesFromControllers() {
        noClasses().that().resideInAPackage("..controller..").or().areAnnotatedWith(RestController.class)
                .should().dependOnClassesThat(resideInAPackage("..repository..").or(assignableTo(Repository.class)))
                .because("o acesso aos dados passa pelo service, onde ficam as regras e as transações")
                .check(PRODUCTION_CLASSES);
    }

    @ParameterizedTest
    @ValueSource(strings = {"store", "user"})
    void shouldNotDependOnVisits(String feature) {
        noClasses().that().resideInAPackage(BASE + "." + feature + "..")
                .should().dependOnClassesThat().resideInAPackage(BASE + ".visit..")
                .because("a dependência é só de visit para store e user; no sentido contrário, use uma interface "
                        + "implementada em visit")
                .check(PRODUCTION_CLASSES);
    }

    @ParameterizedTest
    @ValueSource(strings = {"shared", "config"})
    void shouldNotDependOnFeatures(String basePackage) {
        noClasses().that().resideInAPackage(BASE + "." + basePackage + "..")
                .should().dependOnClassesThat(FEATURES)
                .because("shared e config servem a todas as funcionalidades e não podem conhecer nenhuma")
                .check(PRODUCTION_CLASSES);
    }
}

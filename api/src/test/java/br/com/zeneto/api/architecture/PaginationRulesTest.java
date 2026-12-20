package br.com.zeneto.api.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;

import br.com.zeneto.api.shared.validation.SortableBy;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.RestController;

/** Impede que uma nova listagem aceite ordenação por campos internos da entidade. */
class PaginationRulesTest {

    @Test
    void shouldDeclareSortablePropertiesInEveryPageableEndpoint() {
        methods().that().areDeclaredInClassesThat().areAnnotatedWith(RestController.class)
                .should(declareSortablePropertiesForPageable())
                .check(new ClassFileImporter()
                        .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                        .importPackages("br.com.zeneto.api"));
    }

    private static ArchCondition<JavaMethod> declareSortablePropertiesForPageable() {
        return new ArchCondition<>("anotar todo parâmetro Pageable com @SortableBy") {
            @Override
            public void check(JavaMethod method, ConditionEvents events) {
                method.getParameters().stream()
                        .filter(parameter -> parameter.getRawType().isAssignableTo(Pageable.class))
                        .filter(parameter -> !parameter.isAnnotatedWith(SortableBy.class))
                        .forEach(_ -> events.add(SimpleConditionEvent.violated(method,
                                method.getFullName() + " recebe Pageable sem @SortableBy")));
            }
        };
    }
}

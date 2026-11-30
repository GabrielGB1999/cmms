package com.grash.advancedsearch;

import com.grash.model.Location;
import com.grash.model.WorkOrder;
import com.grash.model.enums.EnumName;
import com.grash.model.enums.Priority;
import com.grash.model.enums.Status;
import com.grash.utils.Helper;
import jakarta.persistence.criteria.*;
import jakarta.persistence.metamodel.EntityType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Arrays;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Ported from grashjs/cmms WrapperSpecificationTest, cut down to the fork's WrapperSpecification
 * (plain lower/like, no unaccent, no collection-path joins). The root's entity type is left unresolved
 * (null) except where a test sets it, so the policy's name deny-list is what's under test there.
 */
@ExtendWith(MockitoExtension.class)
@SuppressWarnings({"unchecked", "rawtypes"})
class WrapperSpecificationTest {

    @Mock
    private Root<Object> root;
    @Mock
    private CriteriaQuery<?> query;
    @Mock(answer = Answers.RETURNS_DEEP_STUBS)
    private CriteriaBuilder cb;
    @Mock
    private Path simplePath;
    @Mock
    private Path entityIdPath;
    @Mock
    private Expression<String> lowerExpression;
    @Mock
    private Predicate mockPredicate;
    @Mock
    private EntityType<Object> entityType;
    @Mock
    private Join<Object, Object> join;

    @BeforeEach
    void setUp() {
        lenient().when(root.getModel()).thenReturn(entityType);
        for (String attr : new String[]{"name", "status", "priority", "createdAt", "relatedEntity"}) {
            lenient().when(root.get(attr)).thenReturn(simplePath);
        }
        lenient().when(simplePath.getJavaType()).thenReturn((Class) String.class);
        lenient().when(cb.lower(any())).thenReturn(lowerExpression);
        lenient().when(cb.like(any(Expression.class), anyString())).thenReturn(mockPredicate);
        lenient().when(cb.notLike(any(Expression.class), anyString())).thenReturn(mockPredicate);
    }

    private Predicate buildSpec(FilterField filterField) {
        return new WrapperSpecification<>(filterField).toPredicate(root, query, cb);
    }

    private FilterField createFilterField(String field, String operation, Object value) {
        return FilterField.builder().field(field).operation(operation).value(value).build();
    }

    @Nested
    class LikeOperations {
        @Test
        void contains_shouldCreateLikePredicate() {
            assertNotNull(buildSpec(createFilterField("name", "cn", "TeSt")));
            verify(cb).like(lowerExpression, "%test%");
        }

        @Test
        void doesNotContain_shouldCreateNotLikePredicate() {
            assertNotNull(buildSpec(createFilterField("name", "nc", "test")));
            verify(cb).notLike(lowerExpression, "%test%");
        }

        @Test
        void beginsWith_shouldCreateLikePredicate() {
            assertNotNull(buildSpec(createFilterField("name", "bw", "test")));
            verify(cb).like(lowerExpression, "test%");
        }

        @Test
        void endsWith_shouldCreateLikePredicate() {
            assertNotNull(buildSpec(createFilterField("name", "ew", "test")));
            verify(cb).like(lowerExpression, "%test");
        }
    }

    @Nested
    class EqualityOperations {
        @Test
        void equal_withNonEntityField_shouldUseDirectEquality() {
            buildSpec(createFilterField("name", "eq", "testValue"));
            verify(cb).equal(simplePath, "testValue");
        }

        @Test
        void equal_withEntityField_shouldUseIdEquality() {
            when(simplePath.getJavaType()).thenReturn((Class) Location.class);
            when(simplePath.get("id")).thenReturn(entityIdPath);
            buildSpec(createFilterField("relatedEntity", "eq", 1L));
            verify(cb).equal(entityIdPath, 1L);
        }

        @Test
        void notEqual_withEntityField_shouldUseIdInequality() {
            when(simplePath.getJavaType()).thenReturn((Class) Location.class);
            when(simplePath.get("id")).thenReturn(entityIdPath);
            buildSpec(createFilterField("relatedEntity", "ne", 1L));
            verify(cb).notEqual(entityIdPath, 1L);
        }
    }

    @Nested
    class NullOperations {
        @Test
        void nul_withNullValue_shouldCreateIsNullPredicate() {
            buildSpec(createFilterField("name", "nu", null));
            verify(cb).isNull(simplePath);
        }

        @Test
        void notNull_withNullValue_shouldCreateIsNotNullPredicate() {
            buildSpec(createFilterField("name", "nn", null));
            verify(cb).isNotNull(simplePath);
        }
    }

    @Nested
    class ComparisonOperations {
        @Test
        void greaterThanEqual_withJsDate_shouldConvertDate() {
            String jsDate = "2024-01-15T10:30:00.000Z";
            Date expectedDate = Helper.getDateFromJsString(jsDate);
            buildSpec(FilterField.builder().field("createdAt").operation("ge").value(jsDate)
                    .enumName(EnumName.JS_DATE).build());
            verify(cb).greaterThanOrEqualTo(eq(simplePath), eq(expectedDate));
        }

        @Test
        void lessThanEqual_withJsDate_shouldConvertDate() {
            String jsDate = "2024-01-15T10:30:00.000Z";
            Date expectedDate = Helper.getDateFromJsString(jsDate);
            buildSpec(FilterField.builder().field("createdAt").operation("le").value(jsDate)
                    .enumName(EnumName.JS_DATE).build());
            verify(cb).lessThanOrEqualTo(eq(simplePath), eq(expectedDate));
        }
    }

    @Nested
    class InOperations {
        @Test
        void in_withPriorityEnum_shouldConvertValues() {
            buildSpec(FilterField.builder().field("priority").operation("in").enumName(EnumName.PRIORITY)
                    .values(Arrays.asList("High", "Low")).build());
            verify(cb.in(simplePath)).value(Priority.HIGH);
            verify(cb.in(simplePath)).value(Priority.LOW);
        }

        @Test
        void in_withStatusEnum_shouldConvertValues() {
            buildSpec(FilterField.builder().field("status").operation("in").enumName(EnumName.STATUS)
                    .values(Arrays.asList("Open", "Complete")).build());
            verify(cb.in(simplePath)).value(Status.OPEN);
            verify(cb.in(simplePath)).value(Status.COMPLETE);
        }

        @Test
        void inManyToMany_shouldUseJoin() {
            when(root.join(anyString(), any(JoinType.class))).thenReturn(join);
            buildSpec(FilterField.builder().field("categories").operation("inm").joinType(JoinType.INNER)
                    .values(Arrays.asList(1L, 2L)).build());
            verify(root).join("categories", JoinType.INNER);
        }

        @Test
        void inManyToMany_withoutJoinType_shouldDefaultToLeft() {
            when(root.join(anyString(), any(JoinType.class))).thenReturn(join);
            buildSpec(FilterField.builder().field("categories").operation("inm")
                    .values(Arrays.asList(1L)).build());
            verify(root).join("categories", JoinType.LEFT);
        }
    }

    @Nested
    class Alternatives {
        @Test
        void withAlternatives_shouldCombineWithOr() {
            FilterField alternative = createFilterField("status", "eq", "COMPLETE");
            buildSpec(FilterField.builder().field("status").operation("eq").value("OPEN")
                    .alternatives(List.of(alternative)).build());
            verify(cb).or(any(Predicate[].class));
        }

        @Test
        void sensitiveAlternative_shouldThrowInvalidSearchField() {
            FilterField alternative = createFilterField("password", "cn", "a");
            FilterField main = FilterField.builder().field("name").operation("cn").value("a")
                    .alternatives(List.of(alternative)).build();
            assertThrows(InvalidSearchFieldException.class, () -> buildSpec(main));
        }
    }

    @Nested
    class FieldValidation {
        @Test
        void sensitiveField_shouldThrowInvalidSearchField() {
            assertThrows(InvalidSearchFieldException.class,
                    () -> buildSpec(createFilterField("password", "eq", "test")));
            verifyNoInteractions(cb);
        }

        @Test
        void nestedSensitiveField_shouldThrowInvalidSearchField() {
            assertThrows(InvalidSearchFieldException.class,
                    () -> buildSpec(createFilterField("owner.password", "eq", "test")));
        }

        @Test
        void fieldOutsideEntityAllowList_shouldThrowInvalidSearchField() {
            when(entityType.getJavaType()).thenReturn((Class) WorkOrder.class);
            assertThrows(InvalidSearchFieldException.class,
                    () -> buildSpec(createFilterField("primaryUser.userSettings", "eq", 1L)));
            assertThrows(InvalidSearchFieldException.class,
                    () -> buildSpec(createFilterField("noSuchField", "eq", 1L)));
            verifyNoInteractions(cb);
        }

        @Test
        void unknownAttribute_shouldBecomeInvalidSearchField() {
            when(root.get("name")).thenThrow(new IllegalArgumentException("Unable to locate attribute"));
            assertThrows(InvalidSearchFieldException.class,
                    () -> buildSpec(createFilterField("name", "eq", "x")));
        }

        @Test
        void invalidOperation_shouldThrowInvalidSearchField() {
            assertThrows(InvalidSearchFieldException.class,
                    () -> buildSpec(createFilterField("name", "unknown", "test")));
        }

        @Test
        void nullOperation_shouldThrowInvalidSearchField() {
            assertThrows(InvalidSearchFieldException.class,
                    () -> buildSpec(createFilterField("name", null, "test")));
        }
    }
}

package com.grash.advancedsearch;

import com.grash.model.OwnUser;

import java.lang.reflect.Field;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.Collection;
import java.util.Map;
import java.util.Set;

/**
 * Decides which dotted property paths a client may filter or sort on.
 * <p>
 * Three rules, checked on every segment of the path:
 * <ol>
 *     <li>no segment may be a secret-looking name ({@link #SENSITIVE_PROPERTIES}), whatever the entity;</li>
 *     <li>every segment must be a real field of the class reached so far (unknown paths are rejected,
 *     collection and map relations are unwrapped to their element/value type);</li>
 *     <li>classes listed in {@link #ALLOWED_FIELDS} only expose the fields listed there, at any depth,
 *     so {@code assignedTo.password}, {@code team.users.userSettings} or {@code company.users.ssoProviderId}
 *     are all rejected.</li>
 * </ol>
 */
public final class SearchFieldPolicy {

    public static final Set<String> SENSITIVE_PROPERTIES = Set.of(
            "password",
            "secret",
            "token"
    );

    // Entities holding credentials or account internals: only these fields are searchable/sortable.
    private static final Map<Class<?>, Set<String>> ALLOWED_FIELDS = Map.of(
            OwnUser.class, Set.of(
                    "id",
                    "firstName",
                    "lastName",
                    "email",
                    "phone",
                    "jobTitle",
                    "rate",
                    "role",
                    "location",
                    "company",
                    "enabled",
                    "lastLogin",
                    "createdAt",
                    "updatedAt"
            )
    );

    private SearchFieldPolicy() {
    }

    /**
     * @param entityClass the JPA entity being searched; may be null when the type is not resolvable
     *                    (e.g. a mocked criteria root), in which case only the name deny-list applies
     * @param field       the dotted field path from the client
     * @throws InvalidSearchFieldException if the path is not allowed
     */
    public static void validate(Class<?> entityClass, String field) {
        if (field == null || field.isBlank()) {
            throw new InvalidSearchFieldException(field);
        }
        String[] segments = field.split("\\.", -1);
        for (String segment : segments) {
            if (segment.isEmpty() || SENSITIVE_PROPERTIES.contains(segment)) {
                throw new InvalidSearchFieldException(field);
            }
        }
        if (entityClass == null) {
            return;
        }
        Class<?> current = entityClass;
        for (int i = 0; i < segments.length; i++) {
            if (current == null) { // previous segment is not traversable (scalar, raw or nested-generic collection)
                throw new InvalidSearchFieldException(field);
            }
            Set<String> allowed = ALLOWED_FIELDS.get(current);
            if (allowed != null && !allowed.contains(segments[i])) {
                throw new InvalidSearchFieldException(field);
            }
            Field f = findField(current, segments[i]);
            if (f == null) {
                throw new InvalidSearchFieldException(field);
            }
            current = i < segments.length - 1 ? unwrapType(f) : null;
        }
    }

    private static Field findField(Class<?> owner, String fieldName) {
        for (Class<?> c = owner; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                return c.getDeclaredField(fieldName);
            } catch (NoSuchFieldException ignored) {
                // keep walking up the hierarchy
            }
        }
        return null;
    }

    private static Class<?> unwrapType(Field f) {
        Class<?> type = f.getType();
        if (Collection.class.isAssignableFrom(type) || Map.class.isAssignableFrom(type)) {
            if (f.getGenericType() instanceof ParameterizedType pt) {
                Type[] args = pt.getActualTypeArguments();
                // element type for Collection, value type for Map
                if (args[args.length - 1] instanceof Class<?> cls) {
                    return cls;
                }
            }
            return null;
        }
        return type;
    }
}

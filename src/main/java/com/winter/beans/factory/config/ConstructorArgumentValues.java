package com.winter.beans.factory.config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Holder for constructor argument values, typically as part of a bean definition.
 *
 * <p>Supports values for a specific index in the constructor argument list as well
 * as for generic argument matches by type or name. The two flavours are stored
 * independently and resolved in two separate passes during constructor resolution:
 *
 * <ol>
 *   <li><em>Indexed arguments</em> — keyed by their zero-based constructor parameter
 *       position.  Added via {@code addIndexedArgumentValue}.</li>
 *   <li><em>Generic arguments</em> — matched positionally to any remaining
 *       unmatched parameter.  Added via {@code addGenericArgumentValue}.</li>
 * </ol>
 *
 * <p>Each argument is stored as a {@link ValueHolder} which carries
 * the raw value, an optional declared type name, and an optional parameter name.
 *
 * @see ValueHolder
 */
public class ConstructorArgumentValues extends Object {

    /** Zero-based index → value holder. Preserves insertion order. */
    private final Map<Integer, ValueHolder> indexedArgumentValues = new LinkedHashMap<>();

    /** Unindexed arguments, matched to parameters by type/name. */
    private final List<ValueHolder> genericArgumentValues = new ArrayList<>();

    // -------------------------------------------------------------------------
    // Constructors
    // -------------------------------------------------------------------------

    /** Create an empty instance. */
    public ConstructorArgumentValues() {
    }

    /**
     * Deep-copy constructor: all {@link ValueHolder} entries are
     * copied so that the two instances do not share mutable state.
     */
    public ConstructorArgumentValues(ConstructorArgumentValues original) {
        for (Map.Entry<Integer, ValueHolder> entry : original.indexedArgumentValues.entrySet()) {
            this.indexedArgumentValues.put(entry.getKey(), entry.getValue().copy());
        }
        for (ValueHolder holder : original.genericArgumentValues) {
            this.genericArgumentValues.add(holder.copy());
        }
    }

    // -------------------------------------------------------------------------
    // Indexed argument values
    // -------------------------------------------------------------------------

    /**
     * Add an argument value for the given index, inferred as a generic Object.
     */
    public void addIndexedArgumentValue(int index, Object value) {
        addIndexedArgumentValue(index, new ValueHolder(value));
    }

    /**
     * Add an argument value for the given index with a declared type.
     */
    public void addIndexedArgumentValue(int index, Object value, String type) {
        addIndexedArgumentValue(index, new ValueHolder(value, type));
    }

    /**
     * Add an argument value holder for the given index.
     *
     * @param index    zero-based constructor parameter position
     * @param newValue the value holder to register
     * @throws IllegalArgumentException if {@code index} is negative
     */
    public void addIndexedArgumentValue(int index, ValueHolder newValue) {
        if (index < 0) {
            throw new IllegalArgumentException("Index must be >= 0, got: " + index);
        }
        this.indexedArgumentValues.put(index, newValue);
    }

    /**
     * Return whether an argument value has been registered for the given index.
     */
    public boolean hasIndexedArgumentValue(int index) {
        return this.indexedArgumentValues.containsKey(index);
    }

    /**
     * Return the argument value held at the given index if it is compatible with
     * the required type and (when provided) the required name.
     *
     * <p>Compatibility rules:
     * <ul>
     *   <li>If the holder has no declared type, it is always considered
     *       type-compatible.</li>
     *   <li>If the holder has a declared type, it must match {@code requiredType}
     *       by simple name equality.</li>
     *   <li>If the holder has no name, it is always considered name-compatible.</li>
     *   <li>If the holder has a name, it must equal {@code requiredName}.</li>
     * </ul>
     *
     * @param index        the constructor parameter index
     * @param requiredType the parameter's Java type, or {@code null} to skip type check
     * @return the matching holder, or {@code null} if none
     */
    public ValueHolder getIndexedArgumentValue(int index, Class<?> requiredType) {
        return getIndexedArgumentValue(index, requiredType, null);
    }

    /**
     * Return the argument value held at the given index if it is compatible with
     * both the required type and the required name.
     *
     * @param index        the constructor parameter index
     * @param requiredType the parameter's Java type, or {@code null} to skip type check
     * @param requiredName the parameter name, or {@code null} to skip name check
     * @return the matching holder, or {@code null} if none
     */
    public ValueHolder getIndexedArgumentValue(int index, Class<?> requiredType, String requiredName) {
        ValueHolder holder = this.indexedArgumentValues.get(index);
        if (holder == null) {
            return null;
        }
        if (matchesType(holder, requiredType)) {
            return null;
        }
        if (!matchesName(holder, requiredName)) {
            return null;
        }
        return holder;
    }

    /**
     * Return an unmodifiable view of the indexed argument values map.
     * Keys are zero-based parameter indices.
     */
    public Map<Integer, ValueHolder> getIndexedArgumentValues() {
        return Collections.unmodifiableMap(this.indexedArgumentValues);
    }

    // -------------------------------------------------------------------------
    // Generic argument values
    // -------------------------------------------------------------------------

    /**
     * Add a generic argument value to be matched by type.
     */
    public void addGenericArgumentValue(Object value) {
        this.genericArgumentValues.add(new ValueHolder(value));
    }

    /**
     * Add a generic argument value to be matched by declared type name.
     */
    public void addGenericArgumentValue(Object value, String type) {
        this.genericArgumentValues.add(new ValueHolder(value, type));
    }

    /**
     * Add a generic argument value holder, unless an identical-value holder is
     * already present (avoids accidental duplicates when merging bean definitions).
     */
    public void addGenericArgumentValue(ValueHolder newValue) {
        if (newValue.getName() != null) {
            // Replace any existing holder with the same name.
            for (int i = 0; i < this.genericArgumentValues.size(); i++) {
                ValueHolder existing = this.genericArgumentValues.get(i);
                if (newValue.getName().equals(existing.getName())) {
                    this.genericArgumentValues.set(i, newValue);
                    return;
                }
            }
        }
        // Avoid duplicates when the exact same raw value is already registered.
        for (ValueHolder existing : this.genericArgumentValues) {
            if (existing.getRawValue() == newValue.getRawValue()
                    && existing.getType() != null
                    && existing.getType().equals(newValue.getType())) {
                return;
            }
        }
        this.genericArgumentValues.add(newValue);
    }

    /**
     * Look for a generic argument value that matches the given required type.
     *
     * @param requiredType the parameter's Java type, or {@code null} to match any
     * @return the first matching holder, or {@code null}
     */
    public ValueHolder getGenericArgumentValue(Class<?> requiredType) {
        return getGenericArgumentValue(requiredType, null, null);
    }

    /**
     * Look for a generic argument value that matches the given required type and name.
     *
     * @param requiredType the parameter's Java type, or {@code null} to skip type check
     * @param requiredName the parameter name, or {@code null} to skip name check
     * @return the first matching holder, or {@code null}
     */
    public ValueHolder getGenericArgumentValue(Class<?> requiredType, String requiredName) {
        return getGenericArgumentValue(requiredType, requiredName, null);
    }

    /**
     * Look for the next generic argument value that matches the given type and name,
     * skipping over entries that are already present in {@code usedValueHolders}.
     *
     * <p>This is the primary resolution method used by the bean factory's constructor
     * resolver during a single {@code getBean} call: it iterates the generic list and
     * returns the first unused, compatible holder.
     *
     * @param requiredType       the parameter's Java type, or {@code null} to match any
     * @param requiredName       the parameter name, or {@code null} to skip name check
     * @param usedValueHolders   holders that have already been consumed in this resolution
     *                           pass, or {@code null} to consider all entries
     * @return the first matching, unused holder, or {@code null}
     */
    public ValueHolder getGenericArgumentValue(
            Class<?> requiredType, String requiredName, Set<ValueHolder> usedValueHolders) {

        for (ValueHolder holder : this.genericArgumentValues) {
            if (usedValueHolders != null && usedValueHolders.contains(holder)) {
                continue;
            }
            if (!matchesName(holder, requiredName)) {
                continue;
            }
            if (matchesType(holder, requiredType)) {
                continue;
            }
            return holder;
        }
        return null;
    }

    /**
     * Return an unmodifiable view of the generic argument values list.
     */
    public List<ValueHolder> getGenericArgumentValues() {
        return Collections.unmodifiableList(this.genericArgumentValues);
    }

    // -------------------------------------------------------------------------
    // Combined lookup
    // -------------------------------------------------------------------------

    /**
     * Look for an argument value, first checking the indexed map at the given
     * index, then falling back to the generic list.
     *
     * @param index        the constructor parameter index
     * @param requiredType the parameter's Java type, or {@code null}
     * @return the matching holder, or {@code null}
     */
    public ValueHolder getArgumentValue(int index, Class<?> requiredType) {
        return getArgumentValue(index, requiredType, null, null);
    }

    /**
     * Look for an argument value by index and type/name, with generic fallback.
     *
     * @param index        the constructor parameter index
     * @param requiredType the parameter's Java type, or {@code null}
     * @param requiredName the parameter name, or {@code null}
     * @return the matching holder, or {@code null}
     */
    public ValueHolder getArgumentValue(int index, Class<?> requiredType, String requiredName) {
        return getArgumentValue(index, requiredType, requiredName, null);
    }

    /**
     * Full-form argument lookup used by the bean factory constructor resolver.
     * Checks the indexed map first; if nothing is found there, scans the generic
     * list while honouring the set of already-consumed holders.
     *
     * @param index              the constructor parameter index
     * @param requiredType       the parameter's Java type, or {@code null}
     * @param requiredName       the parameter name, or {@code null}
     * @param usedValueHolders   holders already consumed in this resolution pass
     * @return the matching holder, or {@code null}
     */
    public ValueHolder getArgumentValue(
            int index, Class<?> requiredType, String requiredName,
            Set<ValueHolder> usedValueHolders) {

        ValueHolder indexed = getIndexedArgumentValue(index, requiredType, requiredName);
        if (indexed != null) {
            return indexed;
        }
        return getGenericArgumentValue(requiredType, requiredName, usedValueHolders);
    }

    // -------------------------------------------------------------------------
    // Utility
    // -------------------------------------------------------------------------

    /**
     * Return the total number of argument values held — indexed plus generic.
     */
    public int getArgumentCount() {
        return this.indexedArgumentValues.size() + this.genericArgumentValues.size();
    }

    /**
     * Return {@code true} if no argument values have been registered at all.
     */
    public boolean isEmpty() {
        return this.indexedArgumentValues.isEmpty() && this.genericArgumentValues.isEmpty();
    }

    /** Remove all registered argument values. */
    public void clear() {
        this.indexedArgumentValues.clear();
        this.genericArgumentValues.clear();
    }

    // -------------------------------------------------------------------------
    // Private helpers
    // -------------------------------------------------------------------------

    /**
     * Check whether {@code holder} is compatible with {@code requiredType}.
     *
     * <ul>
     *   <li>If {@code requiredType} is {@code null} → always compatible.</li>
     *   <li>If the holder has a declared type string → compare by class name
     *       (simple name or fully-qualified).</li>
     *   <li>Otherwise, if the holder carries a non-null value → check
     *       {@code requiredType.isInstance(value)}.</li>
     * </ul>
     */
    private static boolean matchesType(ValueHolder holder, Class<?> requiredType) {
        if (requiredType == null) {
            return false;
        }
        if (holder.getType() != null) {
            String declared = holder.getType();
            return !declared.equals(requiredType.getName())
                    && !declared.equals(requiredType.getSimpleName());
        }
        Object raw = holder.getRawValue();
        if (raw != null) {
            return !requiredType.isInstance(raw);
        }
        // null value with no declared type is considered compatible with any type.
        return false;
    }

    /**
     * Check whether {@code holder} is compatible with {@code requiredName}.
     *
     * <ul>
     *   <li>If {@code requiredName} is {@code null} → always compatible.</li>
     *   <li>If the holder has no name → also compatible (name is unconstrained).</li>
     *   <li>Otherwise → names must match exactly.</li>
     * </ul>
     */
    private static boolean matchesName(ValueHolder holder, String requiredName) {
        if (requiredName == null || holder.getName() == null) {
            return true;
        }
        return requiredName.equals(holder.getName());
    }

    @Override
    public String toString() {
        return "ConstructorArgumentValues[indexed=" + indexedArgumentValues
                + ", generic=" + genericArgumentValues + "]";
    }

    /**
     * Holder for a constructor argument value: a value paired with an optional
     * declared type name and an optional parameter name.
     *
     * <p>Used by {@link ConstructorArgumentValues} as the per-entry holder for
     * both indexed and generic argument lists.
     */
    static class ValueHolder {

        private Object value;

        /** Fully-qualified class name, e.g. "java.lang.String". May be {@code null}. */
        private String type;

        /** Constructor parameter name. May be {@code null}. */
        private String name;

        /**
         * Source configuration object (e.g. an XML Element) for debugging.
         * Not copied in {@link #copy()}.
         */
        private Object source;

        private boolean converted = false;

        private Object convertedValue;

        // -------------------------------------------------------------------------
        // Constructors
        // -------------------------------------------------------------------------

        public ValueHolder(Object value) {
            this.value = value;
        }

        public ValueHolder(Object value, String type) {
            this.value = value;
            this.type  = type;
        }

        public ValueHolder(Object value, String type, String name) {
            this.value = value;
            this.type  = type;
            this.name  = name;
        }

        /** Copy constructor — source is intentionally not carried over. */
        public ValueHolder(ValueHolder original) {
            this.value          = original.value;
            this.type           = original.type;
            this.name           = original.name;
            this.converted      = original.converted;
            this.convertedValue = original.convertedValue;
        }

        // -------------------------------------------------------------------------
        // Accessors
        // -------------------------------------------------------------------------

        public void setValue(Object value) {
            this.value = value;
            this.converted = false;
        }

        public Object getValue() {
            return (this.converted ? this.convertedValue : this.value);
        }

        /** Return the raw, unconverted value as supplied. */
        public Object getRawValue() {
            return this.value;
        }

        public void setType(String type) {
            this.type = type;
        }

        public String getType() {
            return this.type;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getName() {
            return this.name;
        }

        public void setSource(Object source) {
            this.source = source;
        }

        public Object getSource() {
            return this.source;
        }

        // -------------------------------------------------------------------------
        // Conversion state
        // -------------------------------------------------------------------------

        /**
         * Return whether this holder already stores a type-converted value.
         */
        public boolean isConverted() {
            return this.converted;
        }

        /**
         * Store the type-converted value and mark this holder as converted.
         */
        public synchronized void setConvertedValue(Object value) {
            this.converted      = true;
            this.convertedValue = value;
        }

        /**
         * Return the converted value. Only valid after {@link #isConverted()} returns {@code true}.
         */
        public synchronized Object getConvertedValue() {
            return this.convertedValue;
        }

        // -------------------------------------------------------------------------
        // Utility
        // -------------------------------------------------------------------------

        /**
         * Return a shallow copy of this holder. The {@code source} field is not copied.
         */
        public ValueHolder copy() {
            return new ValueHolder(this);
        }

        @Override
        public String toString() {
            return "ConstructorArgumentValue[type=" + type + ", name=" + name + ", value=" + getRawValue() + "]";
        }
    }
}

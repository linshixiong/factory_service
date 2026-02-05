package com.verifone.maintenance.utils;

/**
 * A simple tuple class to hold two related values.
 * Useful for returning multiple values from a method.
 *
 * @param <A> Type of the first element
 * @param <B> Type of the second element
 */
public class TwoTuple<A, B> {
    /** First element of the tuple */
    public final A first;

    /** Second element of the tuple */
    public final B second;

    /**
     * Constructor to create a tuple with two values.
     *
     * @param a First value
     * @param b Second value
     */
    public TwoTuple(A a, B b) {
        this.first = a;
        this.second = b;
    }
}
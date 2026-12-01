package dev.realitypending.core;

/** An encounter stamp only. Individual block searches have no lifetime or column deadline. */
public record ColumnEncounter(long startNanos) { }

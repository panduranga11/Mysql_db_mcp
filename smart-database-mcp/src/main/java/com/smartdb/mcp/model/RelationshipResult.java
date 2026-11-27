package com.smartdb.mcp.model;

import java.util.List;

/**
 * Response envelope for {@code list_relationships}.
 */
public record RelationshipResult(
        String scope,
        int relationshipCount,
        List<ForeignKeyInfo> relationships
) {}

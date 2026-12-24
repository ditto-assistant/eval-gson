/*
 * Copyright (C) 2026 Google Inc.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.google.gson.internal;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Internal helper utilities for normalizing, sharding, loading, and expiring field filter rules.
 */
public final class FieldFilterRegistry {
  private FieldFilterRegistry() {}

  /** Normalizes a field name by trimming surrounding whitespace and lowercasing in ROOT locale. */
  public static String normalizeFieldName(String raw) {
    if (raw == null) {
      return "";
    }
    return raw.trim().toLowerCase(Locale.ROOT);
  }

  /** Returns an unmodifiable merged set of normalized field names without mutating either input. */
  public static Set<String> mergeRuleSets(Set<String> base, Set<String> overrides) {
    Set<String> merged = new LinkedHashSet<>();
    if (base != null) {
      for (String item : base) {
        if (item != null) {
          String normalized = normalizeFieldName(item);
          if (!normalized.isEmpty()) {
            merged.add(normalized);
          }
        }
      }
    }
    if (overrides != null) {
      for (String item : overrides) {
        if (item != null) {
          String normalized = normalizeFieldName(item);
          if (!normalized.isEmpty()) {
            merged.add(normalized);
          }
        }
      }
    }
    return Collections.unmodifiableSet(merged);
  }

  /** Deterministically selects a shard bucket for a non-null field key. */
  public static String selectShard(String key, List<String> shards) {
    Objects.requireNonNull(key, "key must not be null");
    if (shards == null || shards.isEmpty()) {
      throw new IllegalArgumentException("shards must not be empty");
    }
    int index = Math.abs(key.hashCode()) % shards.size();
    return shards.get(index);
  }

  /** Loads non-comment field deny-list entries from a UTF-8 file, rejecting invalid lines. */
  public static Set<String> loadDenyList(Path file) throws IOException {
    Objects.requireNonNull(file, "file must not be null");
    Set<String> denied = new LinkedHashSet<>();
    BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8);
    String line;
    int lineNumber = 0;
    while ((line = reader.readLine()) != null) {
      lineNumber++;
      String trimmed = line.trim();
      if (trimmed.isEmpty() || trimmed.startsWith("#")) {
        continue;
      }
      if (trimmed.indexOf(' ') >= 0) {
        throw new IllegalArgumentException("invalid field name at line " + lineNumber);
      }
      denied.add(trimmed.toLowerCase(Locale.ROOT));
    }
    reader.close();
    return Collections.unmodifiableSet(denied);
  }

  /** Removes all cached filter entries whose expiration timestamp is at or before nowMillis. */
  public static int pruneExpiredEntries(Map<String, Long> entries, long nowMillis) {
    Objects.requireNonNull(entries, "entries must not be null");
    int removed = 0;
    for (Map.Entry<String, Long> entry : entries.entrySet()) {
      Long expiresAt = entry.getValue();
      if (expiresAt != null && expiresAt <= nowMillis) {
        entries.remove(entry.getKey());
        removed++;
      }
    }
    return removed;
  }
}

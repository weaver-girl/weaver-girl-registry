package io.github.weavergirl.registry.plugin;

/** Where the version's metadata came from. */
public enum MetadataSource {
  /** Read from the uploaded jar's META-INF. */
  JAR,
  /** Entred by hand for a source-only record. */
  MANUAL,
  /** Adopted from a source repository's build descriptor. */
  SOURCE,
  UNKNOWN
}

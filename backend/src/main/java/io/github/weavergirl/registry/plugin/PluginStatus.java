package io.github.weavergirl.registry.plugin;

/** Lifecycle of a plugin identity. Versions have their own status. */
public enum PluginStatus {
  ACTIVE,
  DEPRECATED,
  ARCHIVED
}

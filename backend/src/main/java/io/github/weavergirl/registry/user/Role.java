package io.github.weavergirl.registry.user;

/** Ordered by privilege; {@link #canWrite()} and friends read the ordinal. */
public enum Role {
  VIEWER,
  MAINTAINER,
  ADMIN;

  public boolean canWrite() {
    return this != VIEWER;
  }

  public boolean isAdmin() {
    return this == ADMIN;
  }
}

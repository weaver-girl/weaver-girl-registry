package io.github.weavergirl.registry.compat;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class VersionTest {

  @Test
  void comparesSemverNumerically() {
    assertThat(Version.of("1.10.0").compareTo(Version.of("1.9.0"))).isPositive();
    assertThat(Version.of("2.0").compareTo(Version.of("2.0.0"))).isZero();
    assertThat(Version.of("1.0.0").compareTo(Version.of("1.0.1"))).isNegative();
  }

  @Test
  void prereleaseIsOlderThanRelease() {
    assertThat(Version.of("1.0.0-beta.2").compareTo(Version.of("1.0.0"))).isNegative();
    assertThat(Version.of("1.0.0").compareTo(Version.of("1.0.0-rc1"))).isPositive();
    assertThat(Version.of("1.0.0-SNAPSHOT").isPreRelease()).isTrue();
  }

  @Test
  void validatesFormat() {
    assertThat(Version.isValid("1.0.0")).isTrue();
    assertThat(Version.isValid("1.2.3-beta.1")).isTrue();
    assertThat(Version.isValid("latest")).isFalse();
    assertThat(Version.isValid("1.x.0")).isFalse();
    assertThat(Version.isValid("")).isFalse();
    assertThat(Version.isValid(null)).isFalse();
  }

  @Test
  void isAtLeast() {
    assertThat(Version.of("1.0.0").isAtLeast("1.0.0")).isTrue();
    assertThat(Version.of("1.2.0").isAtLeast("1.0.0")).isTrue();
    assertThat(Version.of("0.9.9").isAtLeast("1.0.0")).isFalse();
  }
}

package io.github.weavergirl.registry.plugin;

/** What the plugin does in the instrumented application. */
public enum PluginCategory {
  INSTRUMENTATION("插桩"),
  WEB("Web/服务端"),
  RPC("RPC"),
  DATABASE("数据库/ORM"),
  CACHE("缓存"),
  MESSAGING("消息队列"),
  OBSERVABILITY("可观测"),
  RUNTIME("运行时能力"),
  SECURITY("安全(IAST/RASP)"),
  OTHER("其他");

  private final String label;

  PluginCategory(String label) {
    this.label = label;
  }

  public String getLabel() {
    return label;
  }
}

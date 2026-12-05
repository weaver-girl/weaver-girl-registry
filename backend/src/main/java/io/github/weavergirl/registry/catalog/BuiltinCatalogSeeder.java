package io.github.weavergirl.registry.catalog;

import io.github.weavergirl.registry.config.RegistryProperties;
import io.github.weavergirl.registry.plugin.Plugin;
import io.github.weavergirl.registry.plugin.PluginCategory;
import io.github.weavergirl.registry.plugin.PluginRepository;
import io.github.weavergirl.registry.plugin.PluginStatus;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seeds the catalogue with the built-in capability plugins the agent ships, so a fresh registry
 * is not empty: an operator can see the 126-plugin surface and pin versions into sets. Rows are
 * identities only — no version, no artifact — until a release is uploaded.
 */
@Slf4j
@Component
@org.springframework.core.annotation.Order(1)
public class BuiltinCatalogSeeder implements ApplicationRunner {

  private final PluginRepository plugins;
  private final RegistryProperties properties;

  public BuiltinCatalogSeeder(PluginRepository plugins, RegistryProperties properties) {
    this.plugins = plugins;
    this.properties = properties;
  }

  @Override
  @Transactional
  public void run(ApplicationArguments args) {
    if (!properties.getBootstrap().isSeedBuiltinCatalog()) {
      return;
    }
    int created = 0;
    for (String[] entry : CATALOG) {
      String name = entry[0];
      if (plugins.existsByName(name)) {
        continue;
      }
      Plugin plugin = new Plugin();
      plugin.setName(name);
      plugin.setArtifactName(entry[1]);
      plugin.setDisplayName(entry[2]);
      plugin.setDescription(entry[3]);
      plugin.setCategory(PluginCategory.valueOf(entry[4]));
      plugin.setOwnerTeam("weaver-girl");
      plugin.setHomepage("https://github.com/weaver-girl/weaver-girl");
      plugin.setTags(entry[5]);
      plugin.setStatus(PluginStatus.ACTIVE);
      plugin.setCreatedBy("system");
      plugins.save(plugin);
      created++;
    }
    if (created > 0) {
      log.info("Seeded {} built-in plugin identities into the catalogue", created);
    }
  }

  /**
   * name, artifactId, display name, description, category, tags. Mirrors the capability jars the
   * agent builds today; a release uploaded later attaches real versions to these identities.
   */
  private static final List<String[]> CATALOG =
      List.of(
          row("servlet", "weaver-girl-plugin-servlet", "Servlet 入口", "javax/jakarta Servlet 请求入口与响应状态，HTTP 追踪的起点。", "WEB", "servlet,tomcat,jetty"),
          row("tomcat", "weaver-girl-plugin-tomcat", "Tomcat", "Tomcat 容器请求处理与错误页拦截。", "WEB", "tomcat"),
          row("jetty", "weaver-girl-plugin-jetty", "Jetty", "Jetty 容器请求与连接处理。", "WEB", "jetty"),
          row("undertow", "weaver-girl-plugin-undertow", "Undertow", "Undertow 服务端请求拦截。", "WEB", "undertow"),
          row("springmvc", "weaver-girl-plugin-springmvc", "Spring MVC", "DispatcherServlet 与 HandlerMapping 级别的请求追踪。", "WEB", "spring,springmvc"),
          row("spring", "weaver-girl-plugin-spring", "Spring Core", "Spring Bean 生命周期与 @Async/@Scheduled 上下文传播。", "RUNTIME", "spring"),
          row("jaxrs", "weaver-girl-plugin-jaxrs", "JAX-RS", "JAX-RS 资源方法与过滤器拦截。", "WEB", "jaxrs,jersey,resteasy"),
          row("jersey", "weaver-girl-plugin-jersey", "Jersey", "Jersey 资源方法拦截。", "WEB", "jersey,jaxrs"),
          row("struts2", "weaver-girl-plugin-struts2", "Struts2", "Action 调用与拦截器链。", "WEB", "struts2"),
          row("webflux", "weaver-girl-plugin-webflux", "Spring WebFlux", "Reactor 链路上的请求上下文与 span 传播。", "WEB", "webflux,reactor,spring"),
          row("jdbc", "weaver-girl-plugin-jdbc", "JDBC", "Statement/PreparedStatement 执行、SQL 文本与慢查询归因；IAST 的 SQL sink。", "DATABASE", "jdbc,sql"),
          row("mybatis", "weaver-girl-plugin-mybatis", "MyBatis", "Mapper 方法到 SQL 的关联追踪。", "DATABASE", "mybatis,orm"),
          row("hibernate", "weaver-girl-plugin-hibernate", "Hibernate", "Session 与查询执行拦截。", "DATABASE", "hibernate,orm"),
          row("druid", "weaver-girl-plugin-druid", "Druid 连接池", "连接池指标与等待时间。", "DATABASE", "druid,pool"),
          row("hikari", "weaver-girl-plugin-hikari", "HikariCP", "连接池获取与归还耗时。", "DATABASE", "hikari,pool"),
          row("redis", "weaver-girl-plugin-redis", "Redis (Jedis/Lettuce)", "Redis 客户端命令追踪；IAST 的命令注入 sink。", "CACHE", "redis,jedis,lettuce"),
          row("mongo", "weaver-girl-plugin-mongo", "MongoDB", "Mongo 驱动命令与集合操作。", "DATABASE", "mongo,mongodb"),
          row("elasticsearch", "weaver-girl-plugin-elasticsearch", "Elasticsearch", "ES 客户端请求追踪。", "DATABASE", "elasticsearch"),
          row("httpclient", "weaver-girl-plugin-httpclient", "Apache HttpClient", "出站 HTTP 调用与 header 注入。", "RPC", "httpclient,http"),
          row("okhttp", "weaver-girl-plugin-okhttp", "OkHttp", "OkHttp 出站调用追踪。", "RPC", "okhttp,http"),
          row("resttemplate", "weaver-girl-plugin-resttemplate", "RestTemplate", "Spring RestTemplate 出站调用。", "RPC", "spring,resttemplate"),
          row("feign", "weaver-girl-plugin-feign", "Feign", "Feign 客户端方法与服务间调用。", "RPC", "feign,spring"),
          row("dubbo", "weaver-girl-plugin-dubbo", "Dubbo", "Dubbo 服务提供者与消费者调用链。", "RPC", "dubbo,rpc"),
          row("grpc", "weaver-girl-plugin-grpc", "gRPC", "gRPC 服务端/客户端方法拦截。", "RPC", "grpc,rpc"),
          row("thrift", "weaver-girl-plugin-thrift", "Thrift", "Thrift 方法调用拦截。", "RPC", "thrift,rpc"),
          row("kafka", "weaver-girl-plugin-kafka", "Kafka", "Producer/Consumer 记录追踪与消费上下文。", "MESSAGING", "kafka,messaging"),
          row("rabbitmq", "weaver-girl-plugin-rabbitmq", "RabbitMQ", "AMQP 发布与消费。", "MESSAGING", "rabbitmq,amqp"),
          row("rocketmq", "weaver-girl-plugin-rocketmq", "RocketMQ", "RocketMQ 发送与消费。", "MESSAGING", "rocketmq"),
          row("pulsar", "weaver-girl-plugin-pulsar", "Pulsar", "Pulsar 发布与订阅。", "MESSAGING", "pulsar"),
          row("jms", "weaver-girl-plugin-jms", "JMS", "JMS 消息发送与接收。", "MESSAGING", "jms,messaging"),
          row("netty", "weaver-girl-plugin-netty", "Netty", "Netty ChannelHandler 调用拦截。", "RUNTIME", "netty"),
          row("reactor", "weaver-girl-plugin-reactor", "Reactor", "Reactor 订阅上下文与跨线程传播。", "RUNTIME", "reactor,reactivestreams"),
          row("async", "weaver-girl-plugin-async", "异步执行", "ExecutorService/ForkJoin 任务提交时捕获上下文。", "RUNTIME", "async,executor"),
          row("scheduled", "weaver-girl-plugin-scheduled", "定时任务", "@Scheduled 与 Quartz 任务触发追踪。", "RUNTIME", "scheduled,quartz"),
          row("logging", "weaver-girl-plugin-logging", "日志关联", "把 traceId/spanId 写入 SLF4J MDC 与 Log4j2 ThreadContext。", "OBSERVABILITY", "logging,mdc"),
          row("trace", "weaver-girl-plugin-trace", "方法追踪", "任意方法调用的 span 生成（含注解驱动）。", "OBSERVABILITY", "trace,span"),
          row("exception", "weaver-girl-plugin-exception", "异常监控", "未捕获异常与错误率统计。", "OBSERVABILITY", "exception,error"),
          row("taint", "weaver-girl-runtime-taint", "污点运行时", "运行时污点打标、传播与字符串追踪，IAST 产品的数据流底座。", "SECURITY", "taint,iast,security"),
          row("annotation-scan", "weaver-girl-runtime-annotation-scan", "@WeaveClass 注解扫描", "加载时发现并注册注解式切面。", "RUNTIME", "annotation,aspect"),
          row("health", "weaver-girl-runtime-health", "健康端点", "插件健康检查的聚合与 HTTP 门户。", "OBSERVABILITY", "health,endpoint"),
          row("prometheus", "weaver-girl-runtime-prometheus", "Prometheus 导出", "指标以 Prometheus 文本格式暴露。", "OBSERVABILITY", "prometheus,metrics"),
          row("otlp", "weaver-girl-runtime-otlp", "OTLP 导出", "span/metric 以 OTLP 协议导出。", "OBSERVABILITY", "otlp,opentelemetry"),
          row("json-events", "weaver-girl-runtime-json-events", "JSON 事件导出", "结构化事件以 JSON 行导出。", "OBSERVABILITY", "events,json"),
          row("alert-file", "weaver-girl-runtime-alert-file", "文件告警", "告警规则命中时写入文件通道。", "OBSERVABILITY", "alert"),
          row("config-watch", "weaver-girl-runtime-config-watch", "配置监听", "配置文件变更后热刷新插件配置。", "RUNTIME", "config,hot-reload"),
          row("dynamic-refresh", "weaver-girl-runtime-dynamic-refresh", "动态刷新", "运行时增减 pointcut 与插件参数。", "RUNTIME", "dynamic"),
          row("management-api", "weaver-girl-runtime-management-api", "管理 API", "运行时查询插件、钩子与健康的 HTTP 接口。", "OBSERVABILITY", "management,api"),
          row("diagnostics", "weaver-girl-runtime-diagnostics", "诊断", "类加载与织入问题的自查工具。", "RUNTIME", "diagnostics"),
          row("jmx", "weaver-girl-runtime-jmx", "JMX", "以 MBean 暴露运行时指标。", "OBSERVABILITY", "jmx"),
          row("span-export", "weaver-girl-runtime-span-export", "Span 导出", "SpanProcessor 链与自定义 Sink。", "OBSERVABILITY", "span,trace"),
          row("update-check", "weaver-girl-runtime-update-check", "版本检查", "上报 agent 版本与可用更新。", "RUNTIME", "update"));

  private static String[] row(String name, String artifact, String display, String description, String category, String tags) {
    return new String[] {name, artifact, display, description, category, tags};
  }
}

package ru.afina.accountant.config;

import com.hazelcast.config.*;
import com.hazelcast.core.Hazelcast;
import com.hazelcast.core.HazelcastInstance;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import ru.afina.accountant.properties.RateLimiterProperties;

@Slf4j
@Configuration
@RequiredArgsConstructor
public class HazelcastConfig {

    private final RateLimiterProperties rateLimiterProperties;

    @Value("${hazelcast.cluster-name:accountant-cluster-dev}")
    private String clusterName;

    @Value("${hazelcast.instance-name:accountant-instance-dev}")
    private String instanceName;

    @Value("${hazelcast.port:5701}")
    private int port;

    @Value("${hazelcast.port-count:5}")
    private int portCount;

    @Value("${hazelcast.tcp-ip-members:127.0.0.1}")
    private String tcpIpMembersString;

    @Value("${hazelcast.network-interface:}")
    private String networkInterface;

    @Value("${hazelcast.backup-count:0}")
    private int backupCount;

    @Value("${hazelcast.read-backup-data:false}")
    private boolean readBackupData;

    @Value("${hazelcast.eviction-size:5000}")
    private int evictionSize;

    @Value("${hazelcast.eviction-policy:LRU}")
    private String evictionPolicy;

    @Value("${hazelcast.max-size-policy:PER_NODE}")
    private String maxSizePolicy;

    @Value("${hazelcast.io-thread-count:2}")
    private int ioThreadCount;

    @Value("${hazelcast.operation-thread-count:2}")
    private int operationThreadCount;

    @Value("${hazelcast.event-thread-count:1}")
    private int eventThreadCount;

    @Value("${hazelcast.heartbeat-interval-seconds:10}")
    private int heartbeatIntervalSeconds;

    @Value("${hazelcast.max-no-heartbeat-seconds:120}")
    private int maxNoHeartbeatSeconds;

    @Value("${spring.profiles.active:local}")
    private String activeProfile;

    @PostConstruct
    public void init() {
        log.info("=== Hazelcast Configuration ===");
        log.info("Profile: {}", activeProfile);
        log.info("Cluster: {}", clusterName);
        log.info("Instance: {}", instanceName);
        log.info("Port: {} (count: {})", port, portCount);
        log.info("Members: {}", tcpIpMembersString);
        log.info("Backup Count: {}", backupCount);
        log.info("Network Interface: {}", networkInterface.isEmpty() ? "ANY" : networkInterface);
        log.info("==============================");
    }

    @Bean
    public HazelcastInstance hazelcastInstance() {
        Config config = createConfig();
        HazelcastInstance instance = Hazelcast.newHazelcastInstance(config);
        log.info("Hazelcast instance created: {}", instance.getName());
        return instance;
    }

    private Config createConfig() {
        Config config = new Config();

        config.setClusterName(clusterName);
        config.setInstanceName(instanceName);

        configureNetwork(config);
        configureRateLimiterMap(config);
        configurePerformanceProperties(config);

        // Management Center только для prod (если есть бэкапы)
        if (backupCount > 0) {
            configureRestApi(config);
        }

        return config;
    }

    private void configureNetwork(Config config) {
        NetworkConfig networkConfig = config.getNetworkConfig();

        networkConfig.setPort(port)
                .setPortCount(portCount)
                .setPortAutoIncrement(true);

        // Outbound порты для обоих профилей
        networkConfig.addOutboundPortDefinition(port + "-" + (port + portCount - 1));

        JoinConfig joinConfig = networkConfig.getJoin();

        // Отключаем multicast
        joinConfig.getMulticastConfig().setEnabled(false);

        // Настраиваем TCP/IP discovery
        TcpIpConfig tcpIpConfig = joinConfig.getTcpIpConfig();
        tcpIpConfig.setEnabled(true);

        // Разбиваем строку на участников (разделитель запятая)
        String[] members = tcpIpMembersString.split(",");
        for (String member : members) {
            tcpIpConfig.addMember(member.trim());
        }

        // Таймаут подключения: больше для prod
        tcpIpConfig.setConnectionTimeoutSeconds(backupCount > 0 ? 60 : 30);

        // Настройки интерфейсов
        if (!networkInterface.isEmpty()) {
            InterfacesConfig interfacesConfig = networkConfig.getInterfaces();
            interfacesConfig.setEnabled(true)
                    .addInterface(networkInterface);

            // Для prod ограничиваем интерфейсы
            config.setProperty("hazelcast.socket.bind.any", "false");
            config.setProperty("hazelcast.socket.server.bind.any", "false");
        } else {
            // Для local - любой интерфейс
            config.setProperty("hazelcast.socket.bind.any", "true");
            config.setProperty("hazelcast.socket.server.bind.any", "true");
        }
    }

    private void configureRestApi(Config config) {
        ManagementCenterConfig mcConfig = new ManagementCenterConfig();
        mcConfig.setScriptingEnabled(true);
        config.setManagementCenterConfig(mcConfig);
    }

    private void configureRateLimiterMap(Config config) {
        String mapName = rateLimiterProperties.getMapName();
        MapConfig mapConfig = new MapConfig(mapName);
        int ttl = rateLimiterProperties.getTimeToLiveSeconds();
        int maxIdle = rateLimiterProperties.getMaxIdleSeconds();

        mapConfig.setTimeToLiveSeconds(ttl);
        mapConfig.setMaxIdleSeconds(maxIdle);
        mapConfig.setBackupCount(backupCount);
        mapConfig.setReadBackupData(readBackupData);

        EvictionConfig evictionConfig = new EvictionConfig();
        evictionConfig.setEvictionPolicy(EvictionPolicy.valueOf(evictionPolicy))
                .setSize(evictionSize)
                .setMaxSizePolicy(MaxSizePolicy.valueOf(maxSizePolicy));
        mapConfig.setEvictionConfig(evictionConfig);

        mapConfig.setInMemoryFormat(InMemoryFormat.BINARY);
        // Статистику включаем только для local (backup-count=0)
        mapConfig.setStatisticsEnabled(backupCount == 0);

        config.addMapConfig(mapConfig);

        log.info("Rate limiter map '{}' configured: TTL={}s, MaxIdle={}s, Backup={}",
                mapName, ttl, maxIdle, backupCount);
    }

    private void configurePerformanceProperties(Config config) {
        config.setProperty("hazelcast.logging.type", "slf4j");
        config.setProperty("hazelcast.io.thread.count", String.valueOf(ioThreadCount));
        config.setProperty("hazelcast.operation.thread.count", String.valueOf(operationThreadCount));
        config.setProperty("hazelcast.event.thread.count", String.valueOf(eventThreadCount));
        config.setProperty("hazelcast.heartbeat.interval.seconds", String.valueOf(heartbeatIntervalSeconds));
        config.setProperty("hazelcast.max.no.heartbeat.seconds", String.valueOf(maxNoHeartbeatSeconds));

        // Дополнительные настройки для prod
        if (backupCount > 0) {
            config.setProperty("hazelcast.initial.wait.seconds", "30");
        }
    }

}

# 动态线程池 - Apollo 配置说明

## 功能特性

1. **动态调整能力**
   - 运行时动态调整核心线程数
   - 运行时动态调整最大线程数
   - 运行时动态调整线程存活时间
   - 运行时动态切换拒绝策略

2. **Apollo 配置集成**
   - 配置变更实时生效
   - 无需重启应用
   - 配置变更日志记录

3. **线程池预热**
   - 支持启动时预热核心线程
   - 支持运行时手动预热

## 配置项说明

```properties
# Apollo 配置中心
app.id=SuperThreadPool                    # 应用ID
apollo.meta=http://localhost:8080         # Apollo Meta Server地址
apollo.bootstrap.enabled=true             # 启用Apollo
apollo.bootstrap.namespaces=application   # 命名空间

# 线程池配置
threadpool.poolName=DynamicThreadPool     # 线程池名称
threadpool.corePoolSize=5                 # 核心线程数
threadpool.maximumPoolSize=10             # 最大线程数
threadpool.keepAliveTime=60               # 线程存活时间（秒）
threadpool.queueCapacity=100              # 队列容量
threadpool.prestartCoreThreads=false      # 是否预热核心线程
threadpool.rejectPolicy=abort             # 拒绝策略：abort/caller-runs/discard
```

## API 接口

### 1. 获取监控数据
```bash
GET http://localhost:8080/threadpool/monitor
```

### 2. 动态调整核心线程数
```bash
POST http://localhost:8080/threadpool/corePoolSize?size=8
```

### 3. 动态调整最大线程数
```bash
POST http://localhost:8080/threadpool/maximumPoolSize?size=15
```

### 4. 动态调整线程存活时间
```bash
POST http://localhost:8080/threadpool/keepAliveTime?time=120
```

### 5. 预热核心线程
```bash
POST http://localhost:8080/threadpool/prestartCoreThreads
```

### 6. 提交测试任务
```bash
POST http://localhost:8080/threadpool/submitTask?count=10
```

## 使用示例

### 1. 启动应用
确保 Apollo 配置中心已启动，然后启动应用。

### 2. 在 Apollo 中修改配置
在 Apollo 配置中心修改以下配置，应用会自动感知并生效：
- `threadpool.corePoolSize`
- `threadpool.maximumPoolSize`
- `threadpool.keepAliveTime`
- `threadpool.rejectPolicy`
- `threadpool.prestartCoreThreads`

### 3. 通过 API 动态调整
```bash
# 调整核心线程数为 8
curl -X POST "http://localhost:8080/threadpool/corePoolSize?size=8"

# 查看监控数据
curl http://localhost:8080/threadpool/monitor
```

## 注意事项

1. Apollo 配置中心需要单独部署
2. 如果 Apollo 未配置，应用仍可正常启动，使用本地配置
3. 动态调整参数时会进行合法性校验
4. 配置变更会记录日志

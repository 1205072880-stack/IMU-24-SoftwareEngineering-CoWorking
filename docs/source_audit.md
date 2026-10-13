# 校园食堂订餐系统：第一阶段源码审查报告

审查日期：2026-10-11（Asia/Shanghai）  
项目目录：`D:\校园订餐系统`  
结论：**有条件推荐二次开发。可复用部分页面与基础 CRUD；认证授权、订单定价和钱包核心必须修复或重新实现。当前版本不满足完整业务验收。**

本次已实际克隆、安装项目依赖、编译、执行原有测试、启动前后端、导入独立 MySQL 库，并通过 HTTP + 数据库验证业务。没有升级 Spring Boot，没有改动原业务源码，没有调用 AI、短信或模拟第三方支付接口，没有接入微信平台。

状态约定：PASS = 实际验证通过；FAIL = 实际验证失败；BLOCKED = 环境或依赖阻塞；NOT TESTED = 未执行。静态审查与运行实测在下文分开说明。安全检查中的 FAIL 表示保护失效，不表示接口无法调用。

## 1. 项目基本信息

| 项目 | 结果 |
|---|---|
| 仓库 | https://github.com/1911342723/online-ordering-system-for-campus-cafeterias-through-wechat-mini-programs |
| 默认分支 | `main` |
| Commit SHA | `19e3695125b7cb2963f40abc6d05f97ddbf931b1` |
| 导入 | PASS：目标目录原为空，直接克隆到根目录，没有额外嵌套 |
| 原源码变更 | PASS：审查结束时 `git diff --exit-code` 返回 0；原业务、SQL、POM、package.json 均未修改 |
| 许可证检查 | FAIL：Git 跟踪文件中未找到明确 LICENSE/COPYING 授权文件。公开可下载不等于获得自由修改、复用或再发布许可；应先取得明确授权 |
| Git 子模块 | PASS：没有 `.gitmodules`，`git submodule status` 无输出 |

实际主要结构：

```text
D:\校园订餐系统\
├─ backend\
│  ├─ pom.xml / Dockerfile / README.md
│  ├─ sql\reggie.sql / init-db.sh
│  ├─ src\main\java\com\java_project\reggie\
│  │  ├─ controller / service / mapper / entity / dto
│  │  ├─ common / config / filter / utils / Utiles
│  │  └─ task / websocket / ReggieApplication.java
│  ├─ src\main\resources\application.yml / food_img
│  ├─ src\test\java\...\controller\（2 个测试类）
│  └─ target\reggie-1.0-SNAPSHOT.jar（本次构建）
├─ frontend\
│  ├─ admin\（Vue 3，14 个 views 组件）
│  ├─ merchant\（Vue 3，18 个 views 组件）
│  └─ user\（原生微信小程序，33 个注册页面）
├─ docs\source_audit.md / audit-evidence\（本次报告与证据）
├─ .audit\（本次隔离验收脚本、SQL 副本、进程记录、npm 缓存）
├─ docker-compose.yml / deploy.bat / deploy.sh
├─ start-local.bat / stop-local.bat
└─ README.md / package.json / .env.example / .gitignore
```

后端实际包含 31 个 Controller、36 个实体、37 个 Mapper、7 个 DTO、78 个 Service/实现类文件。入口为 `backend/src/main/java/com/java_project/reggie/ReggieApplication.java`，启用了事务、Servlet 过滤器扫描和定时任务。

### 技术版本

| 后端组件 | 原项目版本 |
|---|---|
| Spring Boot | 2.4.5 |
| Java 编译目标 | 1.8 |
| MyBatis-Plus | 3.4.2 |
| Lombok | 1.18.20 |
| Druid | 1.1.23 |
| FastJSON | 1.2.76 |
| JJWT | 0.11.5 |

两个前端原来都没有锁文件。依照各自 package.json 的版本范围安装，没有修改版本声明；生成的实际版本如下：Vue 3.5.43、Vue Router 4.6.4、Vite 4.5.14、plugin-vue 4.6.2、Element Plus 2.14.7、icons-vue 2.3.2、Axios 1.20.0、ECharts 5.6.0、Sass 1.105.1。完整依赖树见 `audit-evidence/admin-lock.json` 和 `merchant-lock.json`。

## 2. 本地开发环境

| 检查 | 状态 | 实际结果 |
|---|---|---|
| 操作系统/终端 | PASS | 本地 Windows 11，NT 10.0.26200，Windows PowerShell 5.1；SSH_CONNECTION、WSL_DISTRO_NAME 均为空 |
| Git | PASS | 2.51.0.windows.1，实际克隆成功 |
| JDK/JAVA_HOME | PASS | `D:\soft\Java\jdk-1.8`，javac/Maven 使用 Oracle JDK 8u421 |
| PATH 上的 java | PASS | Oracle Java 8u361；与 JAVA_HOME 不一致，本次启动显式使用 JAVA_HOME 下 java.exe |
| Maven | PASS | 3.6.1，`D:\softaware-maven\apache-maven-3.6.1`；沿用现有阿里云镜像/本地缓存 |
| Node/npm | PASS | Node 24.16.0、npm 11.13.0；两端实际构建通过 |
| MySQL | PASS | MySQL Community 8.0.46；MySQL80 服务运行，127.0.0.1:3306 可连接 |
| mysql 命令 | PASS | 不在 PATH，使用 `C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe` |
| Docker/Desktop/Compose | BLOCKED | 未发现 docker/docker-compose 命令或常规 Docker 安装目录；未执行容器构建，不需要为本次原生运行安装它 |
| Redis | NOT TESTED | 未发现 redis-server 命令/对应服务；POM 没有 Redis starter，业务代码仅有禁用缓存的注释，原生运行已证明不需要 Redis |
| GitHub | PASS | git clone 成功；Issues 网页可读。GitHub REST Issues API 曾返回 403，已用网页核对 |
| Maven Central/npm registry | PASS | HTTPS HTTP 200；Maven 实際下载依赖成功、npm 安装成功 |

初始端口：3306 被既有 MySQL80 占用；8080、3000、3001、3307、6379 未发现监听。本次服务仅绑定 `127.0.0.1` 的 8080/3000/3001，没有停止任何原有进程。环境及当前监听快照见 `environment.json`、`ports.json`。

兼容性判断：Spring Boot 2.4.5 官方文档给出的 Java 范围为 8 至 16，Maven 要求 3.3+，本机 JDK 8/Maven 3.6.1 符合，且 Lombok 实际编译通过。因此没有必要为验收升级 Java 或 Spring Boot。原 Dockerfile 使用 JDK 17，与该版本官方兼容范围不一致，不能把本机 JDK 8 成功等同于 Docker 成功。[官方版本要求](https://docs.spring.io/spring-boot/docs/2.4.5/reference/html/getting-started.html)

无需安装新系统级软件。没有修改全局环境变量、系统执行策略、代理、MySQL 服务配置或已有数据库。PowerShell 默认禁止执行 `.ps1`；启动时仅给新建 PowerShell 进程使用 `-ExecutionPolicy Bypass`，未持久修改策略。

## 3. 源码与资源完整性

| 模块 | 状态 | 检查范围及限制 |
|---|---|---|
| README、后端源码 | PASS | POM、入口、分层代码、配置、测试均存在；实际编译打包通过 |
| 管理员 Vue 工程 | PASS | package.json、入口、路由、API、SCSS、Vite、Nginx/Docker 配置齐全，生产构建通过 |
| 商家 Vue 工程 | PASS | 同上；其 WebSocket 开发代理存在缺陷，见问题清单 |
| 学生小程序 | PASS | app.json 中 33 个页面的 js/json/wxml/wxss 文件都存在；这是文件完整性检查 |
| 学生小程序运行 | NOT TESTED | 没有安装/使用微信开发者工具，没有接入微信账号；原生 wx API 不能直接在浏览器运行 |
| SQL 导入 | PASS | 43 张 InnoDB 表、2 个视图成功导入 MySQL 8.0.46 |
| 实体/SQL 全部一致 | FAIL | 36 个实体核对中，UserPreference 有 5 个缺失列；另 35 个未发现映射列缺失。字段类型及业务语义仍需后续逐项迁移验证 |
| 菜品本地图片齐全 | FAIL | 34 条图片引用中 12 条找不到对应文件，涉及 11 个不同文件名；下载接口用默认图片兜底会掩盖缺失 |
| 锁文件 | FAIL | 上游没有 package-lock/yarn/pnpm 锁文件，`.gitignore` 还忽略 package-lock.json，不可复现原作者依赖版本 |

数据库隔离方式：保留 `backend/sql/reggie.sql` 原文，生成 `.audit/isolated-reggie.sql`，**只将反引号包裹的数据库名 reggie 替换为 campus_audit_20261011**。导入前查询确认测试库不存在；再次运行初始化脚本会拒绝覆盖已有库。原 SQL 的建表、索引、种子数据和视图定义未修补，所以缺陷仍可真实复现。禁止直接给原 SQL 加一个 `-D 测试库` 就执行，因为其内部仍有 `USE reggie`。

导入时基础数据：employee 7、user 14、canteen 4、merchant 12、dish 34、orders 26、order_detail 33、balance_record 0。完整表结构、记录数与实体比对见 `audit-evidence/database-audit.json`。实测无数据库外键；关联主要依赖业务代码，已有索引不等于具备钱包并发一致性。

历史 [Issue #2](https://github.com/1911342723/online-ordering-system-for-campus-cafeterias-through-wechat-mini-programs/issues/2) 确有 SQL 缺字段反馈。本次不是沿用该历史结论：当前 SHA 的 `user_preference` 查询实际报 `ERROR 1054: Unknown column 'dish_id'`。缺列为 `dish_id / preference_score / order_count / last_order_time / create_time`。

## 4. 实际命令与构建运行结果

命令均在项目根目录或注明的子目录运行。PowerShell 日志使用 `*>` 重定向，因此部分文件为 UTF-16，可用 PowerShell Get-Content 查看。

```powershell
# 目标目录为空后，直接克隆到该目录
git clone https://github.com/1911342723/online-ordering-system-for-campus-cafeterias-through-wechat-mini-programs.git .
git rev-parse HEAD
git branch --show-current

# backend 目录：没有跳过测试
mvn -B '-Dfile.encoding=UTF-8' verify

# frontend/admin 和 frontend/merchant 分别执行
# 上游没有锁文件，因此使用 install；禁止脚本安装后，esbuild 已随平台可选包可用
npm.cmd install --ignore-scripts --no-fund --cache 'D:\校园订餐系统\.audit\npm-cache'
npm.cmd run build

# admin 目录，另做依赖扫描和实际版本核对
npm.cmd audit --json
npm.cmd ls --depth=0

# 根目录：首次导入独立数据库
python .audit/database_audit.py

# 根目录：后台启动，读取原数据库凭据，仅覆盖子进程环境
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .audit/start-audit.ps1

# 根目录：隔离环境接口、数据库和并发验证
python .audit/api_audit.py
python .audit/extra_checks.py
git diff --exit-code
```

数据库脚本通过 mysql.exe 的标准输入执行 SQL，密码仅放入子进程环境，不输出密码。按用户回复“原来的用就行”，使用原配置的本机 root 凭据连接；没有尝试其他密码，也没有重置数据库账号。

启动脚本的实际后端命令：`$env:JAVA_HOME/bin/java.exe -Dfile.encoding=UTF-8 -jar target/reggie-1.0-SNAPSHOT.jar`。前端实际命令分别为 `node node_modules/vite/bin/vite.js --host 127.0.0.1 --port 3000 --strictPort` 和 3001。后端覆盖 JDBC 数据库为 `campus_audit_20261011`、资源路径为本项目 food_img；豆包 key 覆盖为无效占位符、URL 覆盖为 `http://127.0.0.1:9/disabled`。

| 验证项 | 状态 | 实际结果/证据 |
|---|---|---|
| Maven 依赖解析、Java 编译、打包 | PASS | `maven-verify.log`，BUILD SUCCESS |
| 原有单元测试 | PASS | OrderStatusFlowTest 3 项 + PaymentFlowTest 2 项；0 failure、0 error、0 skipped |
| 测试覆盖充分性 | NOT TESTED | 原测试使用 Mockito；不验证真实 SQL、权限过滤器、事务竞争、浏览器或实际退款，不能代表系统测试全部通过 |
| Spring Boot 启动 | PASS | `backend-start.log`，约 6.5 秒启动完成；监听 127.0.0.1:8080 |
| Spring Boot → MySQL | PASS | 登录、读写订单、余额变动和菜品状态均经实际 API + SQL 确認 |
| 两前端生产构建 | PASS | `admin-build.log`、`merchant-build.log`；18–22 秒完成，存在大分包/Sass 等警告 |
| 两前端开发服务器/HTML | PASS | 3000/3001 均 HTTP 200，返回包含 src/main.js 的 HTML 入口 |
| Vite /api 代理与 Session | PASS | 经 3000/3001 的 `/api/employee/login` 后，用 Cookie 继续查询订单成功 |
| 浏览器渲染、点击登录和页面视觉 | BLOCKED | cua 的 IAB 不可用，浏览器列表为空；未把 HTTP 入口成功算作页面交互通过 |
| 默认 admin 身份正确 | FAIL | admin/123456 可认证，但 SQL 中 role 是 staff，没有原始 admin 角色账号 |
| 隔离测试管理员 | PASS | 仅测试库新增 audit_admin/123456，role=admin；原 admin 数据保留不变 |
| 商家登录 | PASS | zhangsan/123456 返回 merchant，商家订单查询成功 |
| 菜品管理抽样 | PASS | 商家将自有菜品下架再上架，SQL 状态 1→0→1；完整新增/删除/图片上传 NOT TESTED |
| 下单及真实写库 | PASS | 原购物车/提交订单接口产生 orders、order_detail 数据 |
| 钱包单次扣款 | PASS | 20000 分订单，余额 1000.00 元→800.00 元，订单转为 3（商家自动接单） |
| 顺序重复支付 | PASS | 同一订单再次支付，余额仍为 800.00 元；这不是并发幂等性证明 |
| 余额不足 | PASS | 余额 0、订单 100 元被拒绝，订单仍为待支付 |
| 订单流转 | PASS | 测试订单保持 3、再 3→4→5，数据库状态对应变化；推荐偏好更新异常被捕获，不影响接口返回成功 |
| 退款申请 | PASS | 申请写入 refund_status=1；余额仍 800.00，**没有验证完成退款** |
| 实际退款入账 | NOT TESTED | 审查未找到完整审核退款/回补余额/流水链路，不能宣称支持闭环退款 |
| 钱包流水 | FAIL | 已成功扣款，但 balance_record 对应用户记录数仍为 0 |
| 并发扣款一致性 | FAIL | 8 个并发请求，每笔 100 元，初始 500 元，8 单全部付款成功、余额仅降至 200 元 |
| 后端 WebSocket 握手 | PASS | 带商家登录 Session 直接请求 8080，返回 HTTP 101 |
| 商家 Vite WebSocket 链路 | FAIL | 3001 的 /ws/order 握手超时，Vite 只配了 /api 代理 |
| Docker 构建/运行 | BLOCKED | 本机无可用 Docker 通道；没有将原生构建结果当成容器验证 |
| AI/短信/第三方支付调用 | NOT TESTED | 按要求未调用 |

并发样本明确使用测试库中人工构造的 8 笔订单，以隔离检验钱包事务，不是 8 笔前端下单。第一次业务探测使用 100 元测试余额遇到 200 元菜品，正确触发余额不足；随后换用独立测试用户和 1000 元初始余额验证成功支付。保留先前测试数据，报告中的成功支付以最终 `api-audit.json` 为准。不要把测试种子准备不足误判为支付故障。

## 5. 问题清单与修复建议

以下 Java 路径统一相对 `backend/src/main/java/com/java_project/reggie/`。行号对应上述 Commit，原业务文件未改动。

### 严重问题

| 编号 | 问题、证据及验证状态 | 源码位置 | 下一阶段建议 |
|---|---|---|---|
| S1 | FAIL：没有登录也能 PUT 食堂，测试名称写入数据库后已恢复；白名单覆盖整个资源路径，而不是仅公开 GET | `filter/JwtAuthenticationFilter.java:48`、`:52`；`controller/CanteenController.java:150`；`controller/CategoryController.java:29` | 白名单按方法+路径收紧；管理操作统一校验角色。同步排查菜品/公告/分类等写接口 |
| S2 | FAIL：学生 JWT 调用管理订单分页，读到其他用户的 28 笔订单 | `controller/OrderController.java:166`、`:190` | 先判断 admin/merchant，否则拒绝；商家必须绑定正确 merchantId。删除接口 `:430` 同样缺少非商家必须是管理员的判断（删除攻击 NOT TESTED） |
| S3 | FAIL：原价 20000 分的菜品，购物车传 amount=1，生成订单金额为 1.00 分 | `controller/shoppingCartController.java:34`、`:45`；`service/impl/OrderServiceImpl.java:124`、`:126` | 服务端按 dish/setmeal 当前价格重新定价；验证数量、上下架、商家归属；忽略客户端金额与商家字段 |
| S4 | FAIL：并发 8 单实际损坏余额/订单一致性，普通 @Transactional 并不阻止读改写覆盖 | `controller/PaymentController.java:47`、`:84`、`:98`、`:122` | 事务内锁定订单和账户，或条件原子扣款；校验受影响行数；订单状态 CAS、支付幂等键、唯一流水约束 |
| S5 | FAIL：扣款成功却没有消费流水；退款仅登记申请，没有完整余额回补路径 | `controller/PaymentController.java:99`、`:210`、`:309`；`controller/OrderController.java:495`；`backend/sql/reggie.sql:140` | 使用 balance_record 或新账本表记录扣款/退款/管理员调整，事务内同写；明确审批、拒单与取消的退款规则 |
| S6 | FAIL：仅提交测试手机号就签发 JWT；常规 user/login 也允许缺验证码；快捷教师登录可修改身份 | `controller/UserAuthController.java:107`、`:150`；`controller/UserController.java:59` | 关闭快捷入口，统一真实密码登录；服务端校验账号状态/角色，不用客户端选择替代授权 |
| S7 | FAIL：匿名 download 的 ../ 路径能读出上传目录外的项目 README，已用字节对比确认；没有读取任何敏感目标 | `controller/CommonController.java:60`、`:69` | 规范化路径并验证仍在上传根目录；拒绝绝对路径/目录穿越；上传增加认证和类型/大小约束 |
| S8 | 静态检查确认硬编码数据库密码、豆包密钥、JWT 签名密钥；密钥有效性 NOT TESTED，报告不复述值 | `backend/src/main/resources/application.yml:13`、`:31`；`utils/JwtUtil.java:19`；`docker-compose.yml` | 上游密钥应撤销/轮换，后续用本地环境配置；JWT 签名与身份类型验证必须同时处理 |
| S9 | FAIL：缺少明确项目授权文件 | 仓库根目录/跟踪文件清单 | 确认作者授权后再决定代码复用/发布；未授权时只借鉴需求结构，不把该仓库当成无条件可复用底座 |

### 一般问题

| 编号 | 问题、证据及验证状态 | 位置 | 建议 |
|---|---|---|---|
| M1 | FAIL：UserPreference 缺 5 个字段，实际 SQL 查询报错；更新推荐时可被 catch 掩盖 | `entity/UserPreference.java:27`；`backend/sql/reggie.sql:1474`；`controller/OrderController.java:366` | 用版本化 migration 对齐实体和表；推荐可暂时从最小业务范围剥离 |
| M2 | FAIL：admin 的种子角色为 staff，认证成功不等于管理员权限 | `backend/sql/reggie.sql` employee INSERT（约 :415）；`common/AuthHelper.java:44` | 修正正式初始化种子并对三角色做权限回归；本阶段未修改原种子 |
| M3 | FAIL：已取消订单 status=6 再支付，接口返回“已付款无需重复支付”，状态实际上仍为 6 | `controller/PaymentController.java:65`、`:177`、`:250` | 按明确状态集合处理；取消/失败不是“所有 >=2 都已支付” |
| M4 | 静态确认：钱包是元，菜品/订单通常是分，虽然当前 pay 已除以 100，但 SQL 注释与日志缺乏一致约定 | `PaymentController.java:357` 附近的 normalize 方法；`OrderServiceImpl.java:228`；SQL orders/dish/user | 统一金额模型（建议元 DECIMAL + BigDecimal，或全程整数分，二选一）；迁移时核对种子数据与前端 /100 展示 |
| M5 | 静态确认：订单状态 SQL 注释仍为旧 1–5 定义，代码/前端为 1–6；状态4同时被标为配送中/待取餐 | `backend/sql/reggie.sql:985`；`entity/Orders.java:20`；`frontend/user/utils/config.js:36` | 统一状态枚举；自取流程独立明确；为状态转换加原子条件与时间校验 |
| M6 | 静态确认：购物车跨商家统一取第一条的 merchantId，下单未逐项重算与分组；优惠券未校验所属用户；地址仅按 ID 读取 | `service/impl/OrderServiceImpl.java:75`、`:104`、`:150` | 单商家购物车或按商家拆单；校验券/地址所有者。越权优惠券/混单动态测试 NOT TESTED |
| M7 | FAIL：商家开发 WebSocket 无转发；服务器按 URL merchantId 注册会话，缺少会话身份与商家绑定校验 | `frontend/merchant/src/utils/websocket.js:28`；`frontend/merchant/vite.config.js:15`；`websocket/OrderWebSocketHandler.java:28` | 增加 /ws 代理，握手鉴权并绑定服务端 merchantId；跨商家监听动态测试 NOT TESTED |
| M8 | 静态确认：JWT type 未参与 BaseContext 的身份区分；User/Employee 独立表却共用一个 Long ID | `filter/JwtAuthenticationFilter.java:74`；`utils/JwtUtil.java`；`common/AuthHelper.java:28` | 用包含 subjectType、subjectId、role、merchantId 的认证上下文，避免不同表同 ID 混淆 |
| M9 | 静态确认：EmployeeController 返回实体含密码哈希；全局异常原样拼接 e.getMessage，可能泄漏 SQL | `controller/EmployeeController.java:66`、`:118`；`common/GlobalExceptionHandler.java:41` | 返回专用 DTO；统一安全错误码，把异常细节留在日志 |
| M10 | FAIL：npm audit 检出 3 个受影响包（2 moderate、1 high），涉及 ECharts、esbuild、Vite | `audit-evidence/npm-audit.json`；两个 package.json | 定向升级并验证图表/构建兼容性；没有执行 audit fix --force；扫描报告不等于实际可利用性验证 |
| M11 | 静态确认：原启动/停止脚本按端口 taskkill，Docker 启动脚本先 down；本次没有运行这些脚本 | `start-local.bat:51` 附近；`stop-local.bat`；`deploy.sh`、`deploy.bat` | 用本项目 PID+启动时间记录停止进程，端口占用时报错；不要停止未知进程 |
| M12 | 静态确认：SQL 含 CREATE DATABASE/USE reggie、DROP TABLE，使用 MySQL 8 排序规则和 utf8mb3，不等于 README 的 MySQL5.7+通用兼容 | `backend/sql/reggie.sql:22`、`:24`、`:30` | 新项目固定 MySQL8；拆分建库、迁移、种子脚本；逐步统一 utf8mb4 |

### 低优先级问题

- FAIL：11 种菜品图片文件缺失，见 `source-integrity.json`。正式演示应补齐本地授权图片，不依赖兜底同图。
- 静态确认：`reggie.path` 是作者 F 盘绝对路径；本次用进程环境覆盖。后续改为项目配置，不应直接移动用户环境。
- 静态确认：商家 Vite 配置写 3000、npm dev 参数写 5174、脚本用 3001；管理员路由 `/merchant-login` 硬跳 localhost:5174，端口约定混乱。
- 静态确认：管理员/商家工程大量重复 API、布局、样式与页面；根 package.json 单独依赖 ECharts 6，与两端 ECharts 5 不一致，根依赖不参与本次构建。
- 构建 PASS 但大 JS 分包超过 1 MB；后续统一工程时再做按页面/图表组件拆分，不在本阶段大规模改 UI。
- README 提及不存在的 backend/db.sql，实际是 backend/sql/reggie.sql；重复的 OrderDtail/OrderDetail 服务命名降低维护性。
- 本仓库携带论文/文档生成材料。课程交付应引用实际实现与本次测试证据，不应直接将上游论文描述作为已实现事实。

## 6. 免费依赖与外部服务审查

| 组件/功能 | 审查结论 | 本次处理/免费替代 |
|---|---|---|
| Spring Boot、MyBatis-Plus、Maven、Vue、Vite、Router、Axios、Element Plus、ECharts | 可在本机运行，不需要开通收费 API | 复用既有 JDK/Maven/Node；依赖按 package/POM 解析，未购买组件 |
| MySQL Community | 本机现有 Community 8.0.46（mysql --version 标识 GPL） | 新建独立库，未安装付费数据库 |
| Docker Desktop | 当前不可用，且不属于本次必需条件 | 不安装；未来如使用，按当时身份/用途核对免费许可 |
| Redis | Compose 中存在，但当前 Java 代码无生效依赖 | 本阶段不安装、不启动；当前吞吐无需先加缓存 |
| 豆包/火山方舟 | application.yml + DoubaoAIUtil/LLMServiceImpl 存在实际外部 HTTP 调用路径，可能收费 | 未调用；运行环境将密钥置为无效值、URL 置为本机禁用端口。未来删除非必要入口，或用本地销量/分类规则推荐 |
| 微信/支付宝 payMethod、mock、recharge | 代码是本地模拟成功，没有看到这些方法内的真实支付 SDK/支付网络请求；任意非3 payMethod 还会进入模拟成功分支 | 按要求仍未调用相关模拟支付/充值接口。目标系统只保留钱包付款与管理员调整 |
| sendMsg 短信 | 当前仅生成验证码、写 Session、打印日志，没有发短信代码 | 未调用。学生 Web 使用账号密码，无需短信供应商 |
| Unsplash、ui-avatars、Flaticon 等图片 URL | 外部资源依赖，不证明收费，也不保证离线可用/素材再利用授权 | 未主动测试这些服务；后续换成本地有授权资源 |
| JWT、WebSocket、文件上传 | 本地可实现，无需付费身份服务/对象存储 | 修复现有权限，使用本地上传目录和数据库会话/日志 |

本次没有支付费用，没有调用真实支付、收费短信、AI API，也没有上传数据库/用户记录到第三方。依赖下载和 GitHub 文档访问不属于业务收费接口调用。组件可免费使用不等于上游整个仓库已授予复用许可。

## 7. 二次开发可行性与实施建议（未实施）

### 可复用、需修正、需新建的边界

| 部分 | 复用建议 |
|---|---|
| 后端分层、MyBatis-Plus 基础 CRUD、分页、响应封装 | 可保留骨架；逐个补授权、参数验证和 DTO，不把已有 Controller 当成安全接口 |
| 食堂、商家、分类、菜品模型及管理表格 | 复用价值较高；页面最终验证仍待浏览器完成，图片与数据隔离需修正 |
| 管理端/商家端 Vue 组件 | Vue3/Router/Element Plus 技术栈一致，可择优整合，避免两套代码直接机械拼接 |
| 学生端 | 保留业务信息结构与 API 字段参考；WXML/WXSS/Page/wx.request 均需改为 Vue 组件、路由和 Axios，不能直接编译成目标 Web |
| 钱包 | 可参考 BigDecimal、元/分换算、余额不足判断、订单所属校验；读改写扣款、模拟充值、流水缺失不能照搬 |
| 数据库 | 保留核心用户、商家、食堂、菜品、订单/明细数据；需要 migration，不能承诺数据库完全不变 |
| 已有接口 | 浏览分类/食堂/菜品、购物车、订单查询可保留业务语义；认证、可信定价、支付/退款和错误返回契约需调整 |

学生 Web 至少需要：统一登录中的学生身份、注册、食堂/档口/菜单、搜索、购物车、预约时间校验、提交订单、钱包余额/流水、钱包支付、订单列表/详情/取消、取餐码、评价和个人资料。管理员要补完整余额调整及审计，商家要补取餐码核销与拒单退款。

统一 Web 方案：一个 Vue3+Vite 工程，`/login` 公共入口，`/student`、`/merchant`、`/admin` 三个布局路由；共用 Axios、用户会话、错误处理、公共样式，按角色加载菜单。保留路由 meta 作为展示控制，但每个后端接口仍按认证身份授权；同一站点同源代理 API/WebSocket，避免继续跨端口跳转。现有 Session 可以先统一，也可以迁移到带角色的 JWT；不必为了“JWT”同时保留两套冲突认证。

钱包改造：服务端重新报价 → 创建待支付订单 → 原子扣款+条件状态转换+流水同事务 → 商家接单/拒单 → 制作 → 待取餐 → 核销完成。退款使用独立唯一业务流水，并确保重复请求不能重复回补；余额调整只给管理员，要求原因和审计记录。对同订单并发支付、同用户多订单并发、失败回滚、重试退款分别做真实 MySQL 测试。

自取流程建议保留 1待付款/2待接单/3制作中/4待取餐/5已完成/6已取消的统一含义；取餐码应按订单绑定、限定所属商家、一次核销，数据库原子防重。现有表/代码未发现完整取餐码实现，不应把订单号直接当作已完成的取餐码功能。

后续应删减或替换：AddressBook 与学生地址页面、deliveryType=2、固定配送费、配送距离/配送状态/预计送达逻辑；本次未发现值得保留的完整骑手子系统，不宣称仓库已有骑手端。社区笔记、教师认证、成长积分、复杂推荐、优惠券、AI 对话和学生自主充值不属于最小课程目标，建议先移出一期范围。

### 工作量估计

以下是基于当前缺陷的工程估计，**不是实测工期或交付承诺**：有 Spring/Vue 经验的人，授权/数据修正与认证 3–5 人日，钱包订单和自取闭环 5–8 人日，统一 Web 与学生页面 5–8 人日，联调、回归和 UI 统一 3–5 人日，合计约 16–26 人日。本科生边学边做通常更久。难点在权限矩阵、并发事务、数据迁移与接口一致性，不在把菜单放到同一个网站。

最高投入产出比是“复用现有管理页面和领域模型，重做少量错误核心”，而不是整体照搬。完全从零会重复大量菜品/食堂/商家 CRUD；但若无法获得授权，或工期不允许修复严重问题，就不应继续把它当底座，应换有明确许可且更精简的项目或自己实现核心。

## 8. 结论、下一阶段顺序与交付使用

**有条件推荐。** 理由：源码足够完整，本机无需新装系统软件即可编译运行，两个 Vue 端有复用价值；但授权、权限、可信定价、钱包并发与流水存在已实测失败项。当前只适合隔离在本机研究，不满足作为完整订餐系统的最终验收条件。

下一阶段建议顺序（须另行确认，本次没有进入开发）：

1. 确认仓库授权；固定依赖锁文件和初始化基线。
2. 修正数据库/实体、默认角色、资源路径和敏感配置，建立迁移脚本。
3. 统一认证和后端角色/数据归属校验；封闭匿名写入、快捷登录、文件路径漏洞。
4. 实现服务端定价、钱包原子扣款/退款/账本，并用真实 MySQL 做并发回归。
5. 完成预约、自取、取餐码核销与订单状态机。
6. 整合三角色 Vue 工程，开发学生 Web；接入真实 API。
7. 最后统一 UI、补图、优化图表分包，做完整浏览器验收与课程文档。

当前保留的本地服务：

- 管理端：http://127.0.0.1:3000 （测试管理员 `audit_admin / 123456`，仅存在于隔离库）
- 商家端：http://127.0.0.1:3001 （`zhangsan / 123456`）
- 后端：http://127.0.0.1:8080
- 数据库：`campus_audit_20261011`，包含导入样本及本次测试数据；钱包金额全部为模拟值。

上述账号/URL 的接口与服务已验证，浏览器交互尚未验证。原 admin/123456 返回 staff 的问题没有被偷偷修复。两个 Web 端共用同一 localhost Session，未来统一工程应定义明确的身份切换/退出策略。

安全停止本次服务（仅检查本次记录的 PID、进程路径及启动时间，避免误停复用 PID）：

```powershell
cd D:\校园订餐系统
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .audit/stop-audit.ps1
```

停止后可用 `.audit/start-audit.ps1` 重启；若端口占用会报错，不会强杀进程。不要使用原 `stop-local.bat`。不要重复运行数据库初始化来覆盖测试库，也不要把验收探测脚本用于正式数据库；它们会创建测试账号/订单和修改模拟余额。

新增内容：本报告、`docs/audit-evidence` 证据、`.audit` 验收辅助文件、两端 node_modules/生成锁文件/dist、backend/target。项目本地 `.git/info/exclude` 增加 `.audit/` 与商家 dist 排除，没有改动共享 `.gitignore`。因上游忽略 package-lock，另存 `admin-lock.json`/`merchant-lock.json` 供复现；后续获准开发时应正式提交标准锁文件。

关键证据索引：

- `audit-evidence/environment.json`、`ports.json`：工具版本、环境、监听。
- `audit-evidence/maven-verify.log`；`backend/target/surefire-reports/*.txt`：编译和 5 项测试。
- `audit-evidence/admin-install.log`、`merchant-install.log`、两份 build.log：依赖与前端构建。
- `audit-evidence/backend-start.log`、各 dev.log：启动证据。
- `audit-evidence/database-audit.json`、`source-integrity.json`：43 表、实体、页面、图片核对。
- `audit-evidence/api-audit.json`：登录、余额、支付、订单、越权、价格与缺列证据。
- `audit-evidence/extra-checks.json`：并发丢失更新、余额不足、菜品上下架。
- `audit-evidence/transport-checks.json`：目录穿越与 WebSocket 握手。
- `audit-evidence/npm-audit.json`、`admin-lock.json`、`merchant-lock.json`：依赖扫描及固定版本快照。

范围限制：没有运行全部接口和每个页面；未做真实微信环境、Docker、负载容量、全量漏洞扫描、同订单并发支付和故障注入回滚测试。5 项单元测试及以上抽样业务通过，不构成“全系统无缺陷”。本阶段到此停留在源码审查与验收，不包含业务重构或学生 Web 实现。

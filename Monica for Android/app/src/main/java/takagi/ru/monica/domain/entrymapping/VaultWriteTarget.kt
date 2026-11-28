package takagi.ru.monica.domain.entrymapping

/**
 * 写出目标库格式。故意不用 sealed：Kotlin sealed 继承者必须与父类型同编译模块，
 * 而 Gradle 的 main/test 源集是不同模块——测试需要定义第五合成目标（AE3 结构演示），
 * sealed 会在编译期被拒绝。分发完备性由源码守护测试承载，不依赖类型系统穷举。
 */
interface VaultWriteTarget

/** KeePass KDBX 库。 */
data object KeePassTarget : VaultWriteTarget

/** MDBX 库（经引擎仓储路由，当前仅 Mdbx2 生产可用）。 */
data object MdbxTarget : VaultWriteTarget

/** Bitwarden 云端库。 */
data object BitwardenTarget : VaultWriteTarget

/** Monica 本地（Room）。 */
data object MonicaLocalTarget : VaultWriteTarget

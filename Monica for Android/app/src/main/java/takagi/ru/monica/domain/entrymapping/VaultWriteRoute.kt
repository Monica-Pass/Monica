package takagi.ru.monica.domain.entrymapping

/**
 * 同一写出目标内的写入通道。目标格式相同但载荷构建器不同的通道（例如 MDBX 可移植
 * 构建器与原生编辑器）使用不同路由；默认路由保持既有查询与生产装配兼容。
 */
interface VaultWriteRoute

/** 既有写出通道的默认路由。 */
data object DefaultWriteRoute : VaultWriteRoute

package dev.vertexlauncher.core.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        InstanceEntity::class,
        ServerEntity::class,
        ControlLayoutEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class VertexDatabase : RoomDatabase() {
    abstract fun instanceDao(): InstanceDao
    abstract fun serverDao(): ServerDao
    abstract fun controlLayoutDao(): ControlLayoutDao
}

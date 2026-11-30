package com.duoc.mpazpro.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        Usuario::class,
        RevisionUtp::class,
        ConfiguracionDocente::class,
        Actividad::class,
        RegistroProgreso::class,
        Asignatura::class,
        Unidad::class,
        CalificacionUnidad::class
    ],
    version = 6,
    exportSchema = false
)
abstract class MpazDatabase : RoomDatabase() {

    abstract fun usuarioDao(): UsuarioDao
    abstract fun revisionUtpDao(): RevisionUtpDao
    abstract fun configuracionDocenteDao(): ConfiguracionDocenteDao
    abstract fun actividadDao(): ActividadDao
    abstract fun asignaturaDao(): AsignaturaDao
    abstract fun unidadDao(): UnidadDao
    abstract fun calificacionUnidadDao(): CalificacionUnidadDao

    companion object {

        @Volatile
        private var INSTANCE: MpazDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS revisiones_utp (
                        clave TEXT NOT NULL PRIMARY KEY,
                        asignatura TEXT NOT NULL,
                        unidadTitulo TEXT NOT NULL,
                        estado TEXT NOT NULL,
                        observacion TEXT NOT NULL,
                        historial TEXT NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS configuraciones_docente (
                        clave TEXT NOT NULL PRIMARY KEY,
                        asignatura TEXT NOT NULL,
                        unidadTitulo TEXT NOT NULL,
                        objetivosAprendizaje TEXT NOT NULL,
                        limiteIntentos INTEGER NOT NULL,
                        tipoActividad TEXT NOT NULL,
                        instrucciones TEXT NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS asignaturas (
                        idAsignatura INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        nombre TEXT NOT NULL,
                        descripcion TEXT NOT NULL,
                        publicada INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS unidades (
                        idUnidad INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        idAsignatura INTEGER NOT NULL,
                        titulo TEXT NOT NULL,
                        descripcion TEXT NOT NULL,
                        contenido TEXT NOT NULL,
                        preguntasJson TEXT NOT NULL DEFAULT '',
                        publicada INTEGER NOT NULL DEFAULT 0,
                        FOREIGN KEY(idAsignatura)
                            REFERENCES asignaturas(idAsignatura)
                            ON UPDATE NO ACTION
                            ON DELETE CASCADE
                    )
                    """.trimIndent()
                )

                database.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS
                    index_unidades_idAsignatura
                    ON unidades(idAsignatura)
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE unidades ADD COLUMN preguntasJson TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS calificaciones_unidad (
                        idRegistro INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        estudianteNombre TEXT NOT NULL,
                        asignatura TEXT NOT NULL,
                        unidadTitulo TEXT NOT NULL,
                        correctas INTEGER NOT NULL,
                        totalPreguntas INTEGER NOT NULL,
                        nota REAL NOT NULL,
                        aprobado INTEGER NOT NULL,
                        fecha TEXT NOT NULL,
                        sincronizado INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun obtenerInstancia(context: Context): MpazDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MpazDatabase::class.java,
                    "mpaz_pro.db"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6
                    )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
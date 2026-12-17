package com.pokerlanka.mixtube.data.local.migrations

import androidx.room.DeleteTable
import androidx.room.migration.AutoMigrationSpec

@DeleteTable.Entries(
    DeleteTable(
        tableName = "notifications",
    ),
)
class Migration34To35 : AutoMigrationSpec

package com.pokerlanka.flow.data.local.migrations

import androidx.room.DeleteTable
import androidx.room.migration.AutoMigrationSpec

@DeleteTable.Entries(
    DeleteTable(
        tableName = "notes",
    ),
)
class Migration33To34 : AutoMigrationSpec

package com.bitcointracer.core.database

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.bitcointracer.domain.model.Exchange
import com.bitcointracer.domain.model.Timeframe
import com.bitcointracer.domain.model.WidgetMonitoringMode
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Database(
    entities = [
        CandleEntity::class,
        DrawingEntity::class,
        AlertRuleEntity::class,
        JournalEntryEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class BitcoinTracerDatabase : RoomDatabase() {
    abstract fun candleDao(): CandleDao
    abstract fun drawingDao(): DrawingDao
    abstract fun alertRuleDao(): AlertRuleDao
    abstract fun journalDao(): JournalDao
}

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "bitcoin_tracer_prefs")

@Serializable
data class WidgetSnapshotData(
    val exchange: Exchange = Exchange.UPBIT,
    val timeframe: Timeframe = Timeframe.H1,
    val price: Double = 0.0,
    val change24hPercent: Double = 0.0,
    val kimchiPremiumPercent: Double = 0.0,
    val signalBiasLabel: String = "관망 / 방향성 불확실",
    val signalBiasCode: String = "NEUTRAL_UNCERTAIN",
    val bullishScore: Int = 50,
    val bearishScore: Int = 50,
    val topPatternName: String = "감지된 패턴 없음",
    val entryPrice: Double = 0.0,
    val stopLossPrice: Double = 0.0,
    val invalidationPrice: Double = 0.0,
    val rsi14: Double = 50.0,
    val fearGreedValue: Int = 50,
    val fundingRatePercent: Double = 0.01,
    val sparklinePrices: List<Double> = emptyList(),
    val updatedAt: Long = 0L
)

@Singleton
class UserPreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val json = Json { ignoreUnknownKeys = true }

    private object Keys {
        val EXCHANGE = stringPreferencesKey("selected_exchange")
        val TIMEFRAME = stringPreferencesKey("selected_timeframe")
        val WIDGET_MODE = stringPreferencesKey("widget_monitoring_mode")
        val WIDGET_SNAPSHOT = stringPreferencesKey("widget_snapshot_json")
    }

    val selectedExchange: Flow<Exchange> = context.dataStore.data.map { prefs ->
        runCatching { Exchange.valueOf(prefs[Keys.EXCHANGE] ?: Exchange.UPBIT.name) }
            .getOrDefault(Exchange.UPBIT)
    }

    val selectedTimeframe: Flow<Timeframe> = context.dataStore.data.map { prefs ->
        runCatching { Timeframe.valueOf(prefs[Keys.TIMEFRAME] ?: Timeframe.H1.name) }
            .getOrDefault(Timeframe.H1)
    }

    val widgetMonitoringMode: Flow<WidgetMonitoringMode> = context.dataStore.data.map { prefs ->
        runCatching {
            WidgetMonitoringMode.valueOf(prefs[Keys.WIDGET_MODE] ?: WidgetMonitoringMode.BATTERY_SAVER.name)
        }.getOrDefault(WidgetMonitoringMode.BATTERY_SAVER)
    }

    val widgetSnapshot: Flow<WidgetSnapshotData> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.WIDGET_SNAPSHOT] ?: return@map WidgetSnapshotData()
        runCatching { json.decodeFromString<WidgetSnapshotData>(raw) }.getOrDefault(WidgetSnapshotData())
    }

    suspend fun setExchange(exchange: Exchange) {
        context.dataStore.edit { it[Keys.EXCHANGE] = exchange.name }
    }

    suspend fun setTimeframe(timeframe: Timeframe) {
        context.dataStore.edit { it[Keys.TIMEFRAME] = timeframe.name }
    }

    suspend fun setWidgetMonitoringMode(mode: WidgetMonitoringMode) {
        context.dataStore.edit { it[Keys.WIDGET_MODE] = mode.name }
    }

    suspend fun saveWidgetSnapshot(snapshot: WidgetSnapshotData) {
        context.dataStore.edit { it[Keys.WIDGET_SNAPSHOT] = json.encodeToString(snapshot) }
    }
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): BitcoinTracerDatabase =
        Room.databaseBuilder(context, BitcoinTracerDatabase::class.java, "bitcoin_tracer.db")
            .fallbackToDestructiveMigration()
            .build()

    @Provides fun provideCandleDao(db: BitcoinTracerDatabase): CandleDao = db.candleDao()
    @Provides fun provideDrawingDao(db: BitcoinTracerDatabase): DrawingDao = db.drawingDao()
    @Provides fun provideAlertRuleDao(db: BitcoinTracerDatabase): AlertRuleDao = db.alertRuleDao()
    @Provides fun provideJournalDao(db: BitcoinTracerDatabase): JournalDao = db.journalDao()
}

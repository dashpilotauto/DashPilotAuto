package com.dashpilotauto.app.data

import android.content.Context
import com.dashpilotauto.app.engine.AutoMessageProStage
import com.dashpilotauto.app.engine.AutoMessageStageRule

object AutoMessageProSettings {

    private const val NAME = "auto_message_pro_v1"

    private val _configurationRevision =
        kotlinx.coroutines.flow.MutableStateFlow(0L)

    val configurationRevision:
        kotlinx.coroutines.flow.StateFlow<Long> =
            _configurationRevision


    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(
            NAME,
            Context.MODE_PRIVATE
        )

    fun read(
        context: Context,
        stage: AutoMessageProStage
    ): AutoMessageStageRule {

        val p = prefs(context)
        val key = stage.name

        return AutoMessageStageRule(
            enabled = p.getBoolean(
                "${key}_enabled", false
            ),
            delaySeconds = p.getInt(
                "${key}_delay", 2
            ).coerceIn(0, 15),
            templateId = p.getLong(
                "${key}_template", -1L
            ).takeIf { it != -1L }
        )
    }

    fun save(
        context: Context,
        stage: AutoMessageProStage,
        rule: AutoMessageStageRule
    ) {

        val key = stage.name

        prefs(context).edit()
            .putBoolean("${key}_enabled", rule.enabled)
            .putInt(
                "${key}_delay",
                rule.delaySeconds.coerceIn(0, 15)
            )
            .putLong(
                "${key}_template",
                rule.templateId ?: -1L
            )
            .apply()

        _configurationRevision.value =
            _configurationRevision.value + 1L
    }

    fun waitMinutes(context: Context): Int =
        prefs(context)
            .getInt("wait_minutes", 10)
            .coerceIn(5, 30)

    fun setWaitMinutes(
        context: Context,
        minutes: Int
    ) {
        prefs(context).edit()
            .putInt(
                "wait_minutes",
                minutes.coerceIn(5, 30)
            )
            .apply()

        _configurationRevision.value =
            _configurationRevision.value + 1L
    }

    fun readAll(
        context: Context
    ): Map<AutoMessageProStage, AutoMessageStageRule> =
        AutoMessageProStage.values().associateWith {
            read(context, it)
        }
}

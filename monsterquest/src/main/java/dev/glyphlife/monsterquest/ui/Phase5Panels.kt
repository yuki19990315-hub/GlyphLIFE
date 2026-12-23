package dev.glyphlife.monsterquest.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.glyphlife.monsterquest.model.*

/**
 * Phase 5 town panels: EP trial run entry, charm （お守り）
 * equip/shop, passive skill tree, auto-result toggle and
 * exploration-trait readout. Mechanics adapted from Hero's
 * Quest; presentation follows this game's town panels.
 */

@Composable
internal fun TrialPanel(
    state: QuestState, onState: (QuestState) -> Unit
) {
    val epMax = Phase5Rules.trialEpMax(state)
    Column {
        PanelHeader("10", "試練ラン")
        Text(
            "戦闘回数EPで区切る別モード。通常探索は今まで通り無制限。" +
                "戦闘1回=1EP、FOE・場所の主=2EP、ボス=3EP。" +
                "EPが尽きるか倒れたらラン終了で街に戻る。" +
                "集めたパーツ・金・アイテムは全部持ち帰れる（失うものはない）。",
            color = DText, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(6.dp))
        Text(
            "現在のEP上限: " + epMax +
                "（基本20＋最深記録ボーナス" +
                (state.maxDepth / 5).coerceAtMost(10) +
                "＋お守り/スキル" +
                Phase5Rules.bonuses(state).epBonus + "）",
            color = Color(0xFFFFC107),
            style = MaterialTheme.typography.bodyMedium)
        Text(
            "スコア = 最深階×10 ＋ 撃破数×3 ＋ ボス撃破×15。" +
                "ティア1:30 / 2:80 / 3:150 / 4:250 / 5:400。" +
                "報酬: 金（ティア×200＋スコア×2）、ティア2以上で接辞付きパーツ、" +
                "ティア3以上で素体の卵、ティア4以上でお守りの抽選、" +
                "ティア5は卵2個＋レア度3パーツ。",
            color = DMuted, style = MaterialTheme.typography.bodySmall)
        Text(
            "記録: ベストスコア" + state.trialBestScore +
                "（最深B" + state.trialBestDepth + "F）／挑戦" +
                state.trialRuns + "回",
            color = DMuted, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(10.dp))
        val areas = listOf(
            "cave" to "どうくつ", "forest" to "もり",
            "ocean" to "うみ", "volcano" to "かざん")
        for ((area, label) in areas) {
            Button(
                onClick = {
                    onState(CommandBattleRules.startExploration(
                        state, area = area, trial = true))
                },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(6.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF4A148C),
                    contentColor = Color.White)
            ) {
                Text("試練ラン開始（" + label + "）EP" + epMax,
                    fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(8.dp))
        }
        Text(
            "あきらめる・帰還の羽でもラン終了として報酬がもらえる。" +
                "アプリを終了するとランは中断され、報酬はもらえない" +
                "（集めたものは残る）。",
            color = DMuted, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
internal fun GrowthPanel(
    state: QuestState, onState: (QuestState) -> Unit
) {
    Column {
        PanelHeader("11", "お守り・スキル")
        // ---- charm slot
        Text("お守り（パーティ全体で1枠・町で付け替え自由）",
            color = DText, fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleSmall)
        Text(
            "継ぎ足し6スロットとは別枠の一時効果。" +
                "装備中: " + (Phase5Rules.equippedCharm(state)
                    ?.let { it.icon + " " + it.name + "（" +
                        it.description + "）" } ?: "なし"),
            color = Color(0xFFFFC107),
            style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(4.dp))
        for (charm in CharmCatalogue.all) {
            val owned = charm.id in state.ownedCharms
            val equipped = state.equippedCharm == charm.id && owned
            Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(charm.icon + " " + charm.name +
                        if (equipped) " 【装備中】" else "",
                        color = if (owned) DText else DMuted,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyMedium)
                    Text(charm.description, color = DMuted,
                        style = MaterialTheme.typography.labelSmall)
                }
                when {
                    equipped -> Button(
                        onClick = {
                            onState(Phase5Rules.equipCharm(
                                state, ""))
                        },
                        shape = RoundedCornerShape(6.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF262626),
                            contentColor = Color.White)
                    ) { Text("外す") }
                    owned -> Button(
                        onClick = {
                            onState(Phase5Rules.equipCharm(
                                state, charm.id))
                        },
                        shape = RoundedCornerShape(6.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DRed,
                            contentColor = Color.White)
                    ) { Text("装備") }
                    charm.price > 0 -> Button(
                        onClick = {
                            onState(Phase5Rules.buyCharm(
                                state, charm.id))
                        },
                        enabled = state.tapRun.gold >= charm.price,
                        shape = RoundedCornerShape(6.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF262626),
                            contentColor = Color.White)
                    ) { Text(charm.price.toString() + "Gで買う") }
                    else -> Text("試練報酬", color = DMuted,
                        style = MaterialTheme.typography.labelSmall)
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp)
                .background(Color(0xFF1E1E1E)))
        }
        Text(
            "お守りは店のほか、ボス撃破12%・場所の主25%・FOE8%・" +
                "狩猟依頼の報酬・試練ラン報酬でも手に入る。",
            color = DMuted, style = MaterialTheme.typography.labelSmall)
        Spacer(Modifier.height(16.dp))

        // ---- skill tree
        Text("パッシブスキルツリー（プレイヤー共通・永続）",
            color = DText, fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleSmall)
        Text(
            "ポイント: 使える" +
                Phase5Rules.availableSkillPoints(state) +
                " / 獲得" + Phase5Rules.earnedSkillPoints(state) +
                "（殿堂入り×2・領地×1・実績×1・試練ベストティア×1・" +
                "ボス討伐5体ごと×1上限4）",
            color = Color(0xFFFFC107),
            style = MaterialTheme.typography.bodySmall)
        for ((branch, label) in SkillTreeCatalogue.branches) {
            Spacer(Modifier.height(8.dp))
            Text(label + "の枝", color = DText,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.bodyMedium)
            for (node in SkillTreeCatalogue.branchNodes(branch)) {
                val unlocked = node.id in state.skillTreeNodes
                val can = Phase5Rules.canUnlock(state, node.id)
                Row(
                    Modifier.fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .background(
                            if (unlocked) Color(0xFF1B2A1B)
                            else DPanel, RoundedCornerShape(6.dp))
                        .border(1.dp,
                            if (unlocked) Color(0xFF2E7D32)
                            else DLine, RoundedCornerShape(6.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            (if (unlocked) "★ " else "☆ ") +
                                node.name + "（" + node.cost +
                                "pt）",
                            color = DText,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography
                                .bodyMedium)
                        Text(node.description, color = DMuted,
                            style = MaterialTheme.typography
                                .labelSmall)
                    }
                    if (!unlocked) {
                        Button(
                            onClick = {
                                onState(Phase5Rules.unlockNode(
                                    state, node.id))
                            },
                            enabled = can,
                            shape = RoundedCornerShape(6.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = DRed,
                                contentColor = Color.White)
                        ) { Text("習得") }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = { onState(Phase5Rules.respec(state)) },
            enabled = state.skillTreeNodes.isNotEmpty() &&
                state.tapRun.gold >= Phase5Rules.RESPEC_GOLD,
            shape = RoundedCornerShape(6.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF262626),
                contentColor = Color.White)
        ) {
            Text("スキルを振り直す（" +
                Phase5Rules.RESPEC_GOLD + "G）")
        }
        Spacer(Modifier.height(16.dp))

        // ---- exploration traits + auto result
        Text("探索特性（継ぎ足しパーツ連動）",
            color = DText, fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleSmall)
        val traits = Phase5Rules.traitLabels(state)
        if (traits.isEmpty()) {
            Text("翼・脚・尻尾・ランタンの瞳・フクロウの目を継ぐと" +
                "探索が楽になる（必須ではない）",
                color = DMuted,
                style = MaterialTheme.typography.bodySmall)
        } else {
            for (t in traits) {
                Text("・" + t, color = DText,
                    style = MaterialTheme.typography.bodySmall)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("オート結果の最小表示",
                    color = DText, fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.bodyMedium)
                Text("さくせんオート時、演出を飛ばして結果だけ表示",
                    color = DMuted,
                    style = MaterialTheme.typography.labelSmall)
            }
            Switch(
                checked = state.autoResultMinimal,
                onCheckedChange = {
                    onState(state.copy(autoResultMinimal = it))
                })
        }
    }
}

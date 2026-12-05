package com.example.medexpiry.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.medexpiry.util.BudRules
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics

/**
 * 公众教育页。
 *
 * 课程 LO5 要求"唤起意识、教育公众"，第 5 次课也把社区教育列为落地路径之一。
 * 这一页的内容同时可以印成单张，由社区中心派发——所以每一节都写成"能独立看懂的一段话"，
 * 而不是依赖 App 界面的操作说明。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EducationScreen(onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("存药常识") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                "这一页不用拍照也能看。可以读给家人听，也可以让家人读给您听。",
                style = MaterialTheme.typography.bodyMedium,
            )

            EducationCard(
                title = "一、先在药盒上找到日期从哪儿看",
            ) {
                Text(
                    "不知道该看哪一行？按这个顺序找：\n" +
                        "1. 先看盒子最大的一面，找「有效期至」「使用期限」「EXP」这几个词——后面那串日期，就是要记的。\n" +
                        "2. 找不到就翻侧面、盒底，或者看铝箔板背面的印字；眼药水、药膏常把日期印在瓶身或管尾的压痕上。\n" +
                        "3. 药房自己贴的标签也要看：写「开封后 14 天」的，比包装上的日期更优先。\n" +
                        "4. 只找到「生产日期」、找不到「有效期至」的，不要自己往后推算——拿给药房看一眼。\n\n" +
                        "拍照时就对准这一块；实在找不到，用「手动录入」把药名和日期打进去。\n" +
                        "药盒上一般不会印开封日期。开盖那天用笔在盒子上写个「开 11/20」，以后就不必靠记性。",
                )
            }

            EducationCard(
                title = "二、怎么读药盒上的三行字",
            ) {
                Text(
                    "药盒上最容易看错的三个地方：\n" +
                        "1. 批准文号（例如「国药准字 H12345678」）——这是注册编号，不是日期。\n" +
                        "2. 生产日期——可以不管，真正要看的是下一个。\n" +
                        "3. 有效期至——通常写成「2027.03」或「2027年03月」。只写到月份的，表示当月最后一天之前都可以用。",
                )
            }

            EducationCard(
                title = "三、开封以后还能放多久",
            ) {
                Text(
                    "药盒上印的「有效期」是还没有开封时的期限。一旦打开，有些药会很快变质：\n" +
                        "• 眼药水、眼膏：开封后 4 周内用完（《中国药典》）\n" +
                        "• 药房调配的混悬液、抗生素糖浆：7 天内用完，并按标签冷藏\n" +
                        "• 原厂糖浆、口服液：开瓶后约 28 天\n" +
                        "• 胰岛素：开封后约 28 天（室温不超过 30 °C）\n" +
                        "• 药膏：管装约 3 个月；盒装、用手指取的约 1 个月\n" +
                        "片剂和胶囊一般按包装上的有效期，但受潮、变色、碎裂就不要再用。\n\n" +
                        "这些天数是常见做法与标签要求，不是「到期必然变质」的结论；药房标签写了具体天数的，以标签为准。\n\n" +
                        "本应用的规则表：",
                )
                for (form in BudRules.selectable) {
                    val days = form.days
                    Text(
                        "• ${form.label}：" + if (days == null) "按包装有效期" else "开封后 $days 天",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Text(
                    "以上是常见做法，具体以说明书或药师意见为准。如果剂型选「其他」，" +
                        "录入时会请您填「开封后可用多少天」——药房标签写「开封后 14 天」就填 14，" +
                        "我们会按开封日期自动算出停止使用的那一天。",
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            EducationCard(
                title = "四、过期的药怎么处理",
            ) {
                Text(
                    "1. 不要吃，也不要留给别人吃。\n" +
                        "2. 不要冲进马桶、不要倒进洗手池——药物会进入水源。\n" +
                        "3. 不要当普通垃圾随手扔，尤其是药水、药膏这类液体。\n" +
                        "4. 可以交回社区药房或指定回收点（各地安排不同，去之前先打电话问一句）。\n" +
                        "5. 交回前把药名涂掉或撕掉，保护自己的用药隐私。",
                )
            }

            EducationCard(
                title = "五、为什么这几件事值得记下来",
            ) {
                Text(
                    "长者家里常见的风险不是「忘记吃药」，而是「不知道这盒药还能不能吃」。\n" +
                        "把开封日期写在盒子上（例如「开 11/20」），再配一个提醒，就能避免大部分误服。\n\n" +
                        "本应用只做提醒，不提供诊断、剂量或停药建议；有疑问请咨询药师或医生。",
                )
            }
        }
    }
}

@Composable
private fun EducationCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            content()
        }
    }
}

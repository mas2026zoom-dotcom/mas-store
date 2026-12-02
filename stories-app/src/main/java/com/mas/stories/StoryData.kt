package com.mas.stories

import androidx.compose.ui.graphics.Color

data class Episode(
    val n: Int,
    val title: String,
    val sub: String,
    val video: String,
    val thumb: Int,
    val seconds: Int
)

data class Story(
    val id: String,
    val title: String,
    val tagline: String,
    val desc: String,
    val category: String,
    val audience: String,
    val cover: Int,
    val color: Color,
    val episodes: List<Episode> = emptyList(),
    val soon: Boolean = false
)

object Lib {
    val categories = listOf("الكل", "قيم", "مغامرات", "ديني", "أطفال")

    val hh = Story(
        id = "hh",
        title = "حسن وحسين",
        tagline = "توأم، طريقين، وباب واحد",
        desc = "حسن وحسين توأم من حي شعبي. حسن اختار الكتاب، وحسين اختار الشلة. سنين عدّت، وواحد بقى مهندس والتاني ضاع. لحد الليلة اللي وقف فيها حسين على باب أخوه تحت المطر. حكاية عن الفرصة التانية، وإن البيت بيفضل بيت مهما حصل.",
        category = "قيم",
        audience = "عائلة",
        cover = R.drawable.cover_hh,
        color = Color(0xFF4F8CFF),
        episodes = listOf(
            Episode(1, "الحلقة ١: الطريقين", "من الطفولة لحد الباب", "video/ep1.mp4", R.drawable.thumb_ep1, 153),
            Episode(2, "الحلقة ٢: الباب", "الفرصة التانية", "video/ep2.mp4", R.drawable.thumb_ep2, 180)
        )
    )

    val stories = listOf(
        hh,
        Story(
            id = "lantern", title = "الفانوس", tagline = "نور في أحلك ليلة",
            desc = "بيت صغير، وليلة انقطعت فيها الكهربا، وولد عنده فانوس واحد. حكاية عن إن النور اللي بنشاركه بيرجع لنا أكبر.",
            category = "ديني", audience = "عائلة", cover = R.drawable.cover_lantern,
            color = Color(0xFFF5C77E), soon = true
        ),
        Story(
            id = "treasure", title = "الكنز الغرقان", tagline = "خريطة، ولدين، وسر تحت الماية",
            desc = "خريطة قديمة لقاها صياد في شبكته، وطلعة مش هتتنسى. مغامرة عن الشجاعة وإن الكنز الحقيقي مش دايمًا دهب.",
            category = "مغامرات", audience = "كبار", cover = R.drawable.cover_treasure,
            color = Color(0xFF22C7EA), soon = true
        ),
        Story(
            id = "mother", title = "يد أمي", tagline = "اللي فهمناه بعد ما كبرنا",
            desc = "ولد كان بيستغرب كل حاجة بتعملها أمه، لحد ما كبر وشاف الدنيا بعينه. حكاية قصيرة عن الحنية اللي مش بتتشاف غير بعد وقت.",
            category = "قيم", audience = "عائلة", cover = R.drawable.cover_mother,
            color = Color(0xFF9B6BFF), soon = true
        ),
        Story(
            id = "forest", title = "سيد الغابة", tagline = "القوة مش في الزئير",
            desc = "أسد افتكر إن الغابة كلها بتخاف منه، لحد ما اكتشف إن اللي بيتحترم أحسن من اللي بيتخاف. حكاية للأطفال بحيوانات بتحكي.",
            category = "أطفال", audience = "أطفال", cover = R.drawable.cover_forest,
            color = Color(0xFF4ADE80), soon = true
        ),
        Story(
            id = "road", title = "الرحلة", tagline = "قطار الليل",
            desc = "قطار بيعدي مرة واحدة كل ليلة، ومسافر واحد عنده تذكرة لمرة واحدة بس. مغامرة عن الاختيار وإن كل طريق له تمن.",
            category = "مغامرات", audience = "كبار", cover = R.drawable.cover_road,
            color = Color(0xFFFF6B6B), soon = true
        )
    )

    fun byId(id: String): Story = stories.first { it.id == id }
}

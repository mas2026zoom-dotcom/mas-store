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
    val categories = listOf("الكل", "قيم", "ديني")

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
            Episode(2, "الحلقة ٢: الباب", "الفرصة التانية", "video/ep2.mp4", R.drawable.thumb_ep2, 143)
        )
    )

    val lantern = Story(
        id = "lantern",
        title = "الفانوس",
        tagline = "نور في أحلك ليلة",
        desc = "ليلة من ليالي رمضان انقطعت فيها الكهربا عن الحارة كلها. آدم عنده فانوس نحاس قديم ورثه عن جده، وقرر ينزل بيه يوصل النور لجيرانه. خمس حلقات عن إن النور اللي بنشاركه بيكبر، وإن أحلى نور هو اللي بين الناس.",
        category = "ديني",
        audience = "عائلة",
        cover = R.drawable.cover_lantern,
        color = Color(0xFFF5C77E),
        episodes = listOf(
            Episode(1, "الحلقة ١: العتمة", "الفانوس بتاع جدي", "video/lantern1.mp4", R.drawable.thumb_l1, 57),
            Episode(2, "الحلقة ٢: على السلم", "صوت عياط من تحت", "video/lantern2.mp4", R.drawable.thumb_l2, 57),
            Episode(3, "الحلقة ٣: سلمى وعمر", "كريم والكشاف", "video/lantern3.mp4", R.drawable.thumb_l3, 54),
            Episode(4, "الحلقة ٤: شمعة شمعة", "الزيت هيخلص", "video/lantern4.mp4", R.drawable.thumb_l4, 80),
            Episode(5, "الحلقة ٥: نور فوق نور", "الحارة كلها منوّرة", "video/lantern5.mp4", R.drawable.thumb_l5, 54)
        )
    )

    val stories = listOf(
        hh,
        lantern
    )

    fun byId(id: String): Story = stories.first { it.id == id }
}

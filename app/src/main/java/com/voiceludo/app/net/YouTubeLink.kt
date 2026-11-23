package com.voiceludo.app.net

// YouTube link ya 11-character video ID se video ID nikalta hai.
// Maane jaate hain: ID khud, youtube.com/watch?v=ID, m.youtube.com, youtu.be/ID,
// /embed/ID, /shorts/ID, /live/ID — extra params (si=, t=, list=) ke saath bhi.
object YouTubeLink {

    private val ID = Regex("^[A-Za-z0-9_-]{11}$")
    private val IN_TEXT = Regex(
        """(?:[?&]v=|youtu\.be/|youtube\.com/(?:embed|shorts|live|v)/)([A-Za-z0-9_-]{11})(?![A-Za-z0-9_-])"""
    )

    // Server se aayi ya user ki di hui ID ko JS mein dalne se pehle yahi check hota hai (injection se bachav).
    fun isValidId(id: String?): Boolean = id != null && ID.matches(id)

    fun extractVideoId(input: String?): String? {
        val s = input?.trim().orEmpty()
        if (s.isEmpty()) return null
        if (ID.matches(s)) return s
        if (!s.contains("youtu", ignoreCase = true)) return null
        return IN_TEXT.find(s)?.groupValues?.get(1)
    }
}

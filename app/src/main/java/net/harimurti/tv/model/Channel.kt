package net.harimurti.tv.model

import com.google.gson.annotations.SerializedName

class Channel {
    var name: String? = null
    @SerializedName("logo_url")
    var logoUrl: String? = null
    @SerializedName("stream_url")
    var streamUrl: String? = null
    @SerializedName("drm_id")
    var drmId: String? = null
    @SerializedName("user_agent")
    var userAgent: String? = null
    @SerializedName("referer")
    var referer: String? = null
    @SerializedName("tvg_id")
    var tvgId: String? = null
    @SerializedName("tvg_name")
    var tvgName: String? = null
    var origin: String? = null
    @SerializedName("x_forwarded_for")
    var forwardedFor: String? = null
    /** Extra headers spec ("Name: value" lines), from playlist or source. */
    var headers: String? = null
    /** Proxy spec inherited from source; not serialized in playlists. */
    @Transient var proxy: String? = null
}
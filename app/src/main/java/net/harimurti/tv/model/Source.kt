package net.harimurti.tv.model

class Source {
    var path: String = ""
    var active = true
    var epgUrl: String = ""
    // Geo-block workaround, per source. headers: "Name: value" per line or ; separated.
    var headers: String = ""
    // proxy: http://[user:pass@]host:port or socks5://[user:pass@]host:port
    var proxy: String = ""
}
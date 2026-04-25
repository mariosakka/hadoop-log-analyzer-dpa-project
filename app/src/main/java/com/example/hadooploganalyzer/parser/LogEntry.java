package com.example.hadooploganalyzer.parser;

public final class LogEntry {
    private final String ip;
    private final String timestamp;
    private final String method;
    private final String url;
    private final int statusCode;
    private final long responseSize;

    public LogEntry(String ip, String timestamp, String method, String url, int statusCode, long responseSize) {
        this.ip = ip;
        this.timestamp = timestamp;
        this.method = method;
        this.url = url;
        this.statusCode = statusCode;
        this.responseSize = responseSize;
    }

    public String getIp() {
        return ip;
    }

    public String getTimestamp() {
        return timestamp;
    }

    public String getMethod() {
        return method;
    }

    public String getUrl() {
        return url;
    }

    public int getStatusCode() {
        return statusCode;
    }

    public long getResponseSize() {
        return responseSize;
    }
}

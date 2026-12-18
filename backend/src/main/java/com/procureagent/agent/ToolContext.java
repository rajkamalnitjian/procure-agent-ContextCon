package com.procureagent.agent;

/** Which request and run a tool call belongs to. */
public record ToolContext(Long requestId, Long runId) {}

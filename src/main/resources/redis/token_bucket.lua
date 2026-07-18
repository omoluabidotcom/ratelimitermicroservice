local bucketKey = KEYS[1]
local capacity = tonumber(ARGV[1])
local refillTokensPerMinute = tonumber(ARGV[2])
local nowMillis = tonumber(ARGV[3])
local ttlMillis = tonumber(ARGV[4])

local bucket = redis.call('HMGET', bucketKey, 'tokens', 'last_refill_ms')
local tokens = tonumber(bucket[1])
local lastRefillMillis = tonumber(bucket[2])

if tokens == nil or lastRefillMillis == nil then
    tokens = capacity
    lastRefillMillis = nowMillis
else
    local elapsedMillis = math.max(0, nowMillis - lastRefillMillis)
    local tokensToAdd = (elapsedMillis * refillTokensPerMinute) / 60000
    tokens = math.min(capacity, tokens + tokensToAdd)
    lastRefillMillis = nowMillis
end

local allowed = 0
local remainingTokens = math.floor(tokens)
local retryAfterMillis = 0

if tokens >= 1 then
    tokens = tokens - 1
    allowed = 1
    remainingTokens = math.floor(tokens)
else
    local missingTokens = 1 - tokens
    retryAfterMillis = math.max(1, math.ceil((missingTokens * 60000) / refillTokensPerMinute))
end

redis.call('HSET', bucketKey, 'tokens', tostring(tokens), 'last_refill_ms', tostring(lastRefillMillis))
redis.call('PEXPIRE', bucketKey, ttlMillis)

return {allowed, remainingTokens, retryAfterMillis}


package com.hugmom.back.service;

public interface TokenBlacklistService {

    void addToBlacklist(String tokenId, long expireTime);

    boolean isBlacklisted(String tokenId);

    void removeFromBlacklist(String tokenId);
}

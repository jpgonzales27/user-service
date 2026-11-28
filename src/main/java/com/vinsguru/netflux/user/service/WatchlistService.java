package com.vinsguru.netflux.user.service;

import com.vinsguru.netflux.user.dto.AddWatchlistRequest;
import com.vinsguru.netflux.user.exceptions.UserNotFoundException;
import com.vinsguru.netflux.user.repository.UserRepository;
import com.vinsguru.netflux.user.repository.WatchlistRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class WatchlistService {

    private final WatchlistRepository watchlistRepository;
    private final UserRepository userRepository;

    public WatchlistService(WatchlistRepository watchlistRepository,
                            UserRepository userRepository) {
        this.watchlistRepository = watchlistRepository;
        this.userRepository = userRepository;
    }

    public List<Long> getWatchlist(Long userId) {
        ensureUserExists(userId);
        return watchlistRepository.findMovieIdsByUserId(userId);
    }

    @Transactional
    public void add(Long userId, AddWatchlistRequest request) {
        ensureUserExists(userId);
        watchlistRepository.addIfAbsent(userId, request.movieId());
    }

    @Transactional
    public void remove(Long userId, Long movieId) {
        ensureUserExists(userId);
        watchlistRepository.deleteByUserIdAndMovieId(userId, movieId);
    }

    private void ensureUserExists(Long userId) {
        if (!userRepository.existsById(userId)) {
            throw new UserNotFoundException(userId);
        }
    }
}

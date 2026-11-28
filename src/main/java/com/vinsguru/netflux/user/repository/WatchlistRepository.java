package com.vinsguru.netflux.user.repository;

import com.vinsguru.netflux.user.entity.WatchlistItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface WatchlistRepository extends JpaRepository<WatchlistItem, Long> {

    @Query("select w.movieId from WatchlistItem w where w.userId = :userId order by w.id")
    List<Long> findMovieIdsByUserId(Long userId);

    @Modifying
    @Query(value = "INSERT INTO watchlist (user_id, movie_id) VALUES (:userId, :movieId) ON CONFLICT (user_id, movie_id) DO NOTHING",
           nativeQuery = true)
    void addIfAbsent(Long userId, Long movieId);

    @Modifying
    @Query("delete from WatchlistItem w where w.userId = :userId and w.movieId = :movieId")
    void deleteByUserIdAndMovieId(Long userId, Long movieId);
}

package com.example.toresyoku.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.example.toresyoku.entity.User;

/**
 * `user` テーブルへの SQL。実体は resources/mapper/UserMapper.xml。
 *
 * <p>MyBatis ではこの interface に実装を書かない。メソッド名と XML の id が
 * 対応していれば、Spring が起動時に実装を作って注入する。
 */
@Mapper
public interface UserMapper {

    /** ログインIDで1件引く。見つからなければ null。ログイン処理で使う。 */
    User findByLoginId(@Param("loginId") String loginId);

    User findById(@Param("id") Long id);

    int updateDisplayName(@Param("id") Long id, @Param("displayName") String displayName);

    /**
     * ユーザーの行をロックする（SELECT ... FOR UPDATE）。
     * ダッシュボードで同じ日の記録を2つのタブから同時に保存したときに、処理を1つずつ順番に通すため。
     */
    Long lockById(@Param("id") Long id);

    /** 登録。採番された id は引数の user にセットされる。 */
    int insert(User user);

    /** ログインIDの重複チェック用。登録画面で使う。 */
    boolean existsByLoginId(@Param("loginId") String loginId);
}



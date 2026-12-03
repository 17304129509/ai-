package guide;

import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.*;

@Mapper
interface GuideMapper {
    @Insert("INSERT IGNORE INTO guide_migration(version) VALUES ('relational-v1')")
    int claimMigration();

    @Select("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() AND table_name = 'guide_data'")
    int legacyTableExists();

    @Select("SELECT payload FROM guide_data WHERE name = #{name}")
    String legacy(String name);

    @Insert("INSERT INTO route_stop(route_id, position, spot_id) VALUES(#{routeId}, #{position}, #{spotId})")
    void insertStop(@Param("routeId") String routeId, @Param("position") int position, @Param("spotId") String spotId);

    @Select("SELECT spot_id FROM route_stop WHERE route_id = #{id} ORDER BY position")
    List<String> stops(String id);

    @Select("SELECT JSON_MERGE_PATCH(details, JSON_OBJECT('id', `id`, 'sourceId', `source_id`, 'name', `name`, 'area', `area`, 'category', `category`, 'summary', `summary`, 'duration', `duration`, 'tips', `tips`, 'culturalMeaning', `cultural_meaning`, 'detail', `detail`, 'openInfo', `open_info`, 'source', `source`)) FROM scenic_spot ORDER BY seq")
    List<String> spotRows();

    @Insert("INSERT INTO scenic_spot(`id`, `source_id`, `name`, `area`, `category`, `summary`, `duration`, `tips`, `cultural_meaning`, `detail`, `open_info`, `source`, details) VALUES (#{id}, #{sourceId}, #{name}, #{area}, #{category}, #{summary}, #{duration}, #{tips}, #{culturalMeaning}, #{detail}, #{openInfo}, #{source}, #{details})")
    void insertSpot(Map<String, Object> row);

    @Select("SELECT JSON_MERGE_PATCH(details, JSON_OBJECT('id', `id`, 'title', `title`, 'theme', `theme`, 'duration', `duration`, 'description', `description`)) FROM tour_route ORDER BY seq")
    List<String> routeRows();

    @Insert("INSERT INTO tour_route(`id`, `title`, `theme`, `duration`, `description`, details) VALUES (#{id}, #{title}, #{theme}, #{duration}, #{description}, #{details})")
    void insertRoute(Map<String, Object> row);

    @Select("SELECT JSON_MERGE_PATCH(details, JSON_OBJECT('id', `id`, 'title', `title`, 'area', `area`, 'category', `category`, 'content', `content`, 'source', `source`)) FROM knowledge_item ORDER BY seq")
    List<String> knowledgeRows();

    @Insert("INSERT INTO knowledge_item(`id`, `title`, `area`, `category`, `content`, `source`, details) VALUES (#{id}, #{title}, #{area}, #{category}, #{content}, #{source}, #{details})")
    void insertKnowledge(Map<String, Object> row);

    @Select("SELECT JSON_MERGE_PATCH(details, JSON_OBJECT('id', `id`, 'title', `title`, 'area', `area`, 'category', `category`, 'content', `content`, 'source', `source`)) FROM knowledge_item WHERE id = #{id} FOR UPDATE")
    String lockKnowledge(String id);

    @Select("SELECT JSON_MERGE_PATCH(details, JSON_OBJECT('id', `id`, 'name', `name`, 'title', `title`, 'avatar', `avatar`, 'voice', `voice`, 'style', `style`, 'cssClass', `css_class`, 'rate', `rate`, 'pitch', `pitch`, 'voiceSlot', `voice_slot`, 'tagline', `tagline`)) FROM avatar_profile ORDER BY seq")
    List<String> profileRows();

    @Insert("INSERT INTO avatar_profile(`id`, `name`, `title`, `avatar`, `voice`, `style`, `css_class`, `rate`, `pitch`, `voice_slot`, `tagline`, details) VALUES (#{id}, #{name}, #{title}, #{avatar}, #{voice}, #{style}, #{cssClass}, #{rate}, #{pitch}, #{voiceSlot}, #{tagline}, #{details})")
    void insertProfile(Map<String, Object> row);

    @Select("SELECT JSON_MERGE_PATCH(details, JSON_OBJECT('id', `id`, 'profileId', `profile_id`, 'avatar', `avatar`, 'voice', `voice`, 'style', `style`, 'updatedAt', `updated_at`)) FROM avatar_config ORDER BY seq")
    List<String> configRows();

    @Insert("INSERT INTO avatar_config(`id`, `profile_id`, `avatar`, `voice`, `style`, `updated_at`, details) VALUES (#{id}, #{profileId}, #{avatar}, #{voice}, #{style}, #{updatedAt}, #{details})")
    void insertConfig(Map<String, Object> row);

    @Select("SELECT payload FROM (SELECT JSON_MERGE_PATCH(details, JSON_OBJECT('id', `id`, 'time', `time`, 'sessionId', `session_id`, 'query', `query`, 'answer', `answer`, 'engine', `engine`, 'confidence', `confidence`, 'latencyMs', `latency_ms`, 'emotion', `emotion`, 'emotionName', `emotion_name`, 'feedback', `feedback`, 'feedbackAt', `feedback_at`, 'feedbackComment', `feedback_comment`)) AS payload, seq FROM chat_interaction ORDER BY seq DESC LIMIT 600) recent ORDER BY seq")
    List<String> interactionRows();

    @Insert("INSERT INTO chat_interaction(`id`, `time`, `session_id`, `query`, `answer`, `engine`, `confidence`, `latency_ms`, `emotion`, `emotion_name`, `feedback`, `feedback_at`, `feedback_comment`, details) VALUES (#{id}, #{time}, #{sessionId}, #{query}, #{answer}, #{engine}, #{confidence}, #{latencyMs}, #{emotion}, #{emotionName}, #{feedback}, #{feedbackAt}, #{feedbackComment}, #{details})")
    void insertInteraction(Map<String, Object> row);

    @Select("SELECT JSON_MERGE_PATCH(details, JSON_OBJECT('id', `id`, 'time', `time`, 'sessionId', `session_id`, 'query', `query`, 'answer', `answer`, 'engine', `engine`, 'confidence', `confidence`, 'latencyMs', `latency_ms`, 'emotion', `emotion`, 'emotionName', `emotion_name`, 'feedback', `feedback`, 'feedbackAt', `feedback_at`, 'feedbackComment', `feedback_comment`)) FROM chat_interaction WHERE id = #{id} FOR UPDATE")
    String lockInteraction(String id);

    @Update("UPDATE knowledge_item SET title=#{title}, area=#{area}, category=#{category}, content=#{content}, source=#{source}, details=#{details} WHERE id=#{id}")
    void updateKnowledge(Map<String, Object> row);

    @Delete("DELETE FROM knowledge_item WHERE id=#{id}")
    int deleteKnowledge(String id);

    @Update("UPDATE avatar_config SET profile_id=#{profileId}, avatar=#{avatar}, voice=#{voice}, style=#{style}, updated_at=#{updatedAt} WHERE id='active'")
    void updateConfig(Map<String, Object> row);

    @Update("UPDATE chat_interaction SET feedback=#{feedback}, feedback_at=#{feedbackAt}, feedback_comment=#{comment} WHERE id=#{id}")
    void updateFeedback(@Param("id") String id, @Param("feedback") String feedback,
        @Param("feedbackAt") long time, @Param("comment") String comment);
}

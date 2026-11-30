package kore.botssdk.models;

import com.google.gson.JsonElement;
import com.google.gson.annotations.SerializedName;

import java.util.List;

import kore.botssdk.utils.DateUtils;

/**
 * Created by Ramachandra Pradeep on 03-Oct-18.
 */

public class BotHistoryMessage {
    private String _id;
    private String type;
    private String status;
    private String lmodifiedOn;
    private String createdBy;
    private List<Channel> channels = null;
    private List<Component> components = null;
    private String botId;
    private String orgId;
    private String tN;
    private String createdOn;
    // Server epoch millis of the message. Kept as JsonElement so an unexpected type can never break history parsing.
    @SerializedName("timestampValue")
    private JsonElement timestampValue;
    private Integer v;
    private String resourceid;
    private String lmodifiedBy;
    private TagsModel tags;
    private boolean isA;
    private String botLanguage;

    public TagsModel getTags(){
        return tags;
    }

    public void setTags(TagsModel model){
        tags = model;
    }

    public String getId() {
        return _id;
    }

    public void setId(String _id) {
        this._id = _id;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getLmodifiedOn() {
        return lmodifiedOn;
    }

    public void setLmodifiedOn(String lmodifiedOn) {
        this.lmodifiedOn = lmodifiedOn;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(String createdBy) {
        this.createdBy = createdBy;
    }

    public List<Channel> getChannels() {
        return channels;
    }

    public void setChannels(List<Channel> channels) {
        this.channels = channels;
    }

    public List<Component> getComponents() {
        return components;
    }

    public void setComponents(List<Component> components) {
        this.components = components;
    }

    public String getBotId() {
        return botId;
    }

    public void setBotId(String botId) {
        this.botId = botId;
    }

    public String getOrgId() {
        return orgId;
    }

    public void setOrgId(String orgId) {
        this.orgId = orgId;
    }

    public String getTN() {
        return tN;
    }

    public void setTN(String tN) {
        this.tN = tN;
    }

    public String getCreatedOn() {
        return createdOn;
    }

    public void setCreatedOn(String createdOn) {
        this.createdOn = createdOn;
    }

    public Integer getV() {
        return v;
    }

    public void setV(Integer v) {
        this.v = v;
    }

    public String getResourceid() {
        return resourceid;
    }

    public void setResourceid(String resourceid) {
        this.resourceid = resourceid;
    }

    public String getLmodifiedBy() {
        return lmodifiedBy;
    }

    public void setLmodifiedBy(String lmodifiedBy) {
        this.lmodifiedBy = lmodifiedBy;
    }

    public boolean isA() {
        return isA;
    }

    public String getBotLanguage() {
        return botLanguage;
    }

    public void setBotLanguage(String botLanguage) {
        this.botLanguage = botLanguage;
    }

    /**
     * Epoch millis of the server "timestampValue" field, or 0 if it is absent or not numeric.
     */
    public long getTimestampValue() {
        try {
            if (timestampValue != null && timestampValue.isJsonPrimitive() && timestampValue.getAsJsonPrimitive().isNumber()) {
                return timestampValue.getAsLong();
            }
        } catch (Exception ignored) {
        }
        return 0L;
    }

    /**
     * Message time in epoch millis: the server "timestampValue" when present, otherwise "createdOn" parsed as UTC.
     * Never throws; falls back to the current time if neither value is usable.
     */
    public long getCreatedTimeMillis() {
        long ts = getTimestampValue();
        if (ts > 0) return ts;
        try {
            return DateUtils.parseUtcIsoMillis(createdOn);
        } catch (Exception e) {
            return System.currentTimeMillis();
        }
    }
}

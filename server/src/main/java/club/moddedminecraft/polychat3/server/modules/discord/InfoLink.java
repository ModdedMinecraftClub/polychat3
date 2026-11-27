package club.moddedminecraft.polychat3.server.modules.discord;

/**
 * One entry of info_links in config/discord.jsonc: a button under the info message that opens a web page, for
 * example the rules or the website.
 */
public class InfoLink {
    /** The most characters Discord takes as a button's label. */
    static final int MAX_LABEL = 80;
    /** The most characters Discord takes as a button's address. */
    static final int MAX_URL = 512;
    /**
     * What a web address looks like, for {@link String#matches}: http or https ({@code s?} is "an s or none"), then
     * {@code ://}, then one or more characters that aren't spaces ({@code \S+}).
     */
    static final String WEB_ADDRESS = "https?://\\S+";

    //These match the exact names in the jsonc config
    private String label;
    private String url;

    /** The text on the button. */
    public String getLabel() {
        return label;
    }

    /** The web address the button opens. */
    public String getUrl() {
        return url;
    }

    /**
     * @throws IllegalArgumentException if the label is missing, blank or too long, or the url is missing, isn't a
     *         web address or is too long.
     */
    void validate() {
        if (getLabel() == null || getLabel().trim().isEmpty() || getLabel().length() > MAX_LABEL) {
            throw new IllegalArgumentException(
                    "info_links needs a label of 1 to " + MAX_LABEL + " characters, has " + label);
        }
        if (getUrl() == null || !getUrl().matches(WEB_ADDRESS) || getUrl().length() > MAX_URL) {
            throw new IllegalArgumentException(
                    "info_links needs a url that starts with http:// or https://, of at most " + MAX_URL
                            + " characters, has " + url);
        }
    }
}

package polycube.polycore.commands;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.serialization.DataResult;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.ParseContext;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.network.chat.Component;
import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.PermissionLevel;
import polycube.polycore.PolyCore;
import polycube.polycore.text.TextComponents;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

@SuppressWarnings({"unused", "RedundantThrows"})
public abstract class PolyCommand {
    private final String name;
    private final String description;
    private final PermissionLevel permissionLevel;
    private final boolean hasQuickAlias;
    private final List<String> aliases;

    public String modId = PolyCore.MOD_ID;
    public TextComponents textComponents = TextComponents.of(modId);
    public final CommandResult commandResult = new CommandResult();

    public PolyCommand(String name, String description, PermissionLevel permissionLevel) {
        this(name, description, permissionLevel, false);
    }

    public PolyCommand(String name, String description, PermissionLevel permissionLevel, boolean hasQuickAlias) {
        this(name, description, permissionLevel, hasQuickAlias, List.of());
    }

    public PolyCommand(String name, String description, PermissionLevel permissionLevel, boolean hasQuickAlias, List<String> aliases) {
        this.name = name;
        this.description = description;
        this.permissionLevel = permissionLevel;
        this.hasQuickAlias = hasQuickAlias;
        this.aliases = aliases;
    }

    protected PolyCommand setInfo(String modId, String modName) {
        this.modId = modId;
        this.textComponents = TextComponents.of(modName);
        return this;
    }

    protected String getName() {
        return name;
    }

    protected String getDescription() {
        return description.endsWith(".") ? description : description + ".";
    }

    protected Component getFullDescription(CommandSourceStack source) {
        String path = this.modId + " " + this.name;
        var message = textComponents.header("/" + path).append("\n" + this.getDescription());
        var parseBox = source.getServer().getCommands().parseBox();
        var context = ParseContext.of(source);
        var node = PolyCommands.visibleSubcommands(parseBox, context, this.modId).get(this.name);
        if (node != null) {
            appendUsage(message, node, context, "/" + path, "/" + path + " ");
        }
        if (this.hasQuickAlias) {
            var shortcuts = new ArrayList<String>();
            shortcuts.add("/" + this.name);
            for (String alias : this.aliases) shortcuts.add("/" + alias);
            message.append(TextComponents.field("Shortcuts", TextComponents.value(String.join(", ", shortcuts))));
        }
        return message;
    }

    private static void appendUsage(net.minecraft.network.chat.MutableComponent message,
                                    com.mojang.brigadier.tree.CommandNode<ParseContext> node,
                                    ParseContext context, String usage, String prompt) {
        if (node.getCommand() != null) {
            message.append("\n  ").append(TextComponents.run(usage, prompt));
        }
        for (var child : node.getChildren()) {
            if (child.canUse(context) && !child.getName().equals("help")) {
                appendUsage(message, child, context, usage + " " + child.getUsageText(), prompt);
            }
        }
    }

    protected PermissionLevel getPermissionLevel() {
        return this.permissionLevel;
    }

    protected PermissionCheck getPermissionCheck() {
        return commandLevel(permissionLevel);
    }

    protected boolean hasQuickAlias() {
        return this.hasQuickAlias;
    }

    protected List<String> getAliases() {
        return this.aliases;
    }

    public LiteralArgumentBuilder<CommandSourceStack> getCommand(String name) {
        return Commands.literal(name)
                .requires(Commands.hasPermission(getPermissionCheck()))
                .executes(e -> execute(e.getSource()))
                .then(Commands.literal("help").executes(e -> {
                    e.getSource().sendSuccess(() -> this.getFullDescription(e.getSource()), false);
                    return 1;
                }));

    }

    public LiteralArgumentBuilder<CommandSourceStack> getCommand(String name, CommandBuildContext buildContext) {
        return getCommand(name);
    }

    public List<LiteralArgumentBuilder<CommandSourceStack>> getCommands(CommandBuildContext buildContext) {
        var commands = new ArrayList<LiteralArgumentBuilder<CommandSourceStack>>();
        var aliases = new ArrayList<>(getAliases());
        aliases.add(name);
        for (String alias : aliases) {
            commands.add(getCommand(alias, buildContext));
        }
        return commands;
    }

    protected static Predicate<CommandSourceStack> hasPermission(PermissionLevel level) {
        return Commands.hasPermission(commandLevel(level));
    }

    private static PermissionCheck commandLevel(PermissionLevel level) {
        return new PermissionCheck.Require(new Permission.HasCommandLevel(level));
    }

    protected int execute(CommandSourceStack source) throws CommandSyntaxException {
        source.sendFailure(textComponents.error("Incomplete command. Choose one of the forms below.").append("\n").append(this.getFullDescription(source)));
        return 0;
    }

    public static SuggestionProvider<CommandSourceStack> suggest(BiFunction<CommandContext<? extends SuggestionContext>, SuggestionsBuilder, List<String>> provider) {
        return SuggestionProviders.serverOnly((server, context, builder) -> {
            provider.apply(context, builder).forEach(builder::suggest);
            return builder.buildFuture();
        });
    }

    public static SuggestionProvider<CommandSourceStack> suggest(Function<CommandContext<?>, List<String>> provider) {
        return SuggestionProviders.serverOnly((server, context, builder) ->
                SuggestionContext.suggest(provider.apply(context), builder));
    }

    public static SuggestionProvider<CommandSourceStack> suggest(Supplier<List<String>> provider) {
        return suggest(context -> provider.get());
    }

    public final class CommandResult {

        private CommandResult() {}

        private final DynamicCommandExceptionType ERROR = new DynamicCommandExceptionType(
                message -> textComponents.error(message.toString())
        );

        public <T> T require(DataResult<T> result) throws CommandSyntaxException {
            return result.getOrThrow(ERROR::create);
        }
    }
}

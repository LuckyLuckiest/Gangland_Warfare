package org.luckyraven.gangland.file.configuration;

import org.luckyraven.keystone.message.MessageProvider;
import org.bukkit.configuration.file.YamlConfiguration;
import org.luckyraven.gangland.util.GanglandChatUtil;

import java.util.ArrayList;
import java.util.List;

public enum Messages {

	// prefixes
	PREFIX("Normal.Prefix", Type.OTHER),
	INFORMATION_PREFIX("Information.Prefix", Type.OTHER),
	COMMAND_PREFIX("Commands.Prefix", Type.OTHER),
	ERROR_PREFIX("Errors.Prefix", Type.OTHER),

	// date
	SECOND("Time_Unit.Second", Type.OTHER),
	MINUTE("Time_Unit.Minute", Type.OTHER),
	HOUR("Time_Unit.Hour", Type.OTHER),
	DAY("Time_Unit.Day", Type.OTHER),
	WEEK("Time_Unit.Week", Type.OTHER),
	YEAR("Time_Unit.Year", Type.OTHER),

	// commands - arguments
	ARGUMENTS_MISSING("Commands.Syntax.Missing_Arguments", Type.COMMAND),
	ARGUMENTS_WRONG("Commands.Syntax.Wrong_Arguments", Type.COMMAND),
	ARGUMENTS_DONT_EXIST("Commands.Syntax.Doesnt_Exist", Type.COMMAND),

	// commands - item money
	ITEM_MONEY_GAVE("Commands.Item.Money.Gave", Type.COMMAND),
	ITEM_MONEY_INVALID("Commands.Item.Money.Invalid", Type.ERROR),
	ITEM_MONEY_NOT_HELD("Commands.Item.Money.Not_Held", Type.ERROR),
	ITEM_MONEY_NOT_REGISTERED("Commands.Item.Money.Not_Registered", Type.ERROR),
	ITEM_MONEY_LIST_HEADER("Commands.Item.Money.List_Header", Type.COMMAND),

	// commands - wanted
	WANTED_CLEARED_OTHER("Commands.Wanted.Cleared_Other", Type.COMMAND),

	// commands - economy
	BALANCE_PLAYER("Commands.Economy.Balance.Player", Type.COMMAND),
	BALANCE_TARGET("Commands.Economy.Balance.Target", Type.COMMAND),
	FREE_TRANSACTION("Commands.Economy.Money.Free", Type.COMMAND),
	DEPOSIT_MONEY_PLAYER("Commands.Economy.Money.Player.Add", Type.COMMAND),
	WITHDRAW_MONEY_PLAYER("Commands.Economy.Money.Player.Take", Type.COMMAND),
	SET_MONEY_PLAYER("Commands.Economy.Money.Player.Set", Type.COMMAND),
	RESET_MONEY_PLAYER("Commands.Economy.Money.Player.Reset", Type.COMMAND),
	DEPOSIT_MONEY_TARGET("Commands.Economy.Money.Target.Add", Type.COMMAND),
	WITHDRAW_MONEY_TARGET("Commands.Economy.Money.Target.Take", Type.COMMAND),
	SET_MONEY_TARGET("Commands.Economy.Money.Target.Set", Type.COMMAND),
	RESET_MONEY_TARGET("Commands.Economy.Money.Target.Reset", Type.COMMAND),

	// commands - bank
	BANK_CREATED("Commands.Bank.Create.Created_Bank", Type.COMMAND),
	BANK_CREATE_FEE("Commands.Bank.Create.Bank_Fee", Type.COMMAND),
	BANK_CREATE_CONFIRM("Commands.Bank.Create.Confirm_Timer", Type.COMMAND),
	BANK_REMOVED("Commands.Bank.Remove.Removed_Bank", Type.COMMAND),
	BANK_REMOVE_CONFIRM("Commands.Bank.Remove.Confirm_Timer", Type.COMMAND),
	BANK_EXIST("Commands.Bank.Have_Bank", Type.COMMAND),
	BANK_BALANCE_PLAYER("Commands.Bank.Balance.Player", Type.COMMAND),
	BANK_BALANCE_TARGET("Commands.Bank.Balance.Target", Type.COMMAND),
	BANK_MONEY_DEPOSIT_PLAYER("Commands.Bank.Money.Player_Add", Type.COMMAND),
	BANK_MONEY_WITHDRAW_PLAYER("Commands.Bank.Money.Player_Take", Type.COMMAND),
	BANK_MONEY_DEPOSIT_TARGET("Commands.Bank.Money.Target_Add", Type.COMMAND),
	BANK_MONEY_WITHDRAW_TARGET("Commands.Bank.Money.Target_Take", Type.COMMAND),
	BANK_RESETCAP_SUCCESS("Commands.Bank.Reset_Cap.Player", Type.COMMAND),
	BANK_RESETCAP_ALL_SUCCESS("Commands.Bank.Reset_Cap.All", Type.COMMAND),

	// commands - banker NPC
	BANKER_DEPOSIT_SUCCESS("Commands.Banker.Deposit_Success", Type.COMMAND),
	BANKER_WITHDRAW_SUCCESS("Commands.Banker.Withdraw_Success", Type.COMMAND),
	BANKER_UPGRADE_SUCCESS("Commands.Banker.Upgrade_Success", Type.COMMAND),
	BANKER_REMOVED("Commands.Banker.Removed", Type.COMMAND),
	BANKER_RENAMED("Commands.Banker.Renamed", Type.COMMAND),
	BANKER_NO_ACCOUNT("Errors.Banker.No_Account", Type.ERROR),
	BANKER_INSUFFICIENT_CASH("Errors.Banker.Insufficient_Cash", Type.ERROR),
	BANKER_INSUFFICIENT_BANK_FUNDS("Errors.Banker.Insufficient_Bank_Funds", Type.ERROR),
	BANKER_DAILY_DEPOSIT_REACHED("Errors.Banker.Daily_Deposit_Reached", Type.ERROR),
	BANKER_CAP_EXCEEDED("Errors.Banker.Cap_Exceeded", Type.ERROR),
	BANKER_UPGRADE_MAX_TIER("Errors.Banker.Upgrade_Max_Tier", Type.ERROR),
	BANKER_UPGRADE_INSUFFICIENT_FUNDS("Errors.Banker.Upgrade_Insufficient_Funds", Type.ERROR),
	BANKER_TIER_MISSING("Errors.Banker.Tier_Missing", Type.ERROR),
	BANKER_NAME_EMPTY("Errors.Banker.Name_Empty", Type.ERROR),
	BANKER_LOOK_AT("Errors.Banker.Look_At", Type.ERROR),
	BANKER_NOT_A_BANKER("Errors.Banker.Not_Banker", Type.ERROR),
	BANKER_CREATE_SUCCESS("Commands.Banker.Create_Success", Type.COMMAND),
	BANKER_RENAME_SUCCESS("Commands.Banker.Rename_Success", Type.COMMAND),
	BANKER_CREATE_ALREADY_HAS_ACCOUNT("Errors.Banker.Already_Has_Account", Type.ERROR),
	BANKER_CREATE_CANNOT_AFFORD("Errors.Banker.Cannot_Afford_Creation", Type.ERROR),
	BANKER_CREATE_NAME_EMPTY("Errors.Banker.Create_Name_Empty", Type.ERROR),
	BANKER_RENAME_CANNOT_AFFORD("Errors.Banker.Rename_Cannot_Afford", Type.ERROR),
	BANKER_RENAME_NAME_EMPTY("Errors.Banker.Rename_Name_Empty", Type.ERROR),
	BANKER_RENAME_NAME_UNCHANGED("Errors.Banker.Rename_Name_Unchanged", Type.ERROR),
	BANKER_LOAN_WEEKLY_SUCCESS("Commands.Banker.Loan_Weekly_Success", Type.COMMAND),
	BANKER_LOAN_MONTHLY_SUCCESS("Commands.Banker.Loan_Monthly_Success", Type.COMMAND),
	BANKER_LOAN_ON_COOLDOWN("Errors.Banker.Loan_On_Cooldown", Type.ERROR),
	BANKER_LOAN_DISABLED("Errors.Banker.Loan_Disabled", Type.ERROR),
	BANKER_LOAN_CAP_FULL("Errors.Banker.Loan_Cap_Full", Type.ERROR),

	// commands - gang
	GANG_CREATED("Commands.Gang.Create.Created_Gang", Type.COMMAND),
	GANG_CREATE_FEE("Commands.Gang.Create.Gang_Fee", Type.COMMAND),
	GANG_CREATE_CONFIRM("Commands.Gang.Create.Confirm_Timer", Type.COMMAND),
	GANG_REMOVED("Commands.Gang.Remove.Removed_Gang", Type.COMMAND),
	GANG_REMOVE_CONFIRM("Commands.Gang.Remove.Confirm_Timer", Type.COMMAND),
	PLAYER_IN_GANG("Commands.Gang.Available.Player_In_Gang", Type.COMMAND),
	TARGET_IN_GANG("Commands.Gang.Available.Target_In_Gang", Type.COMMAND),
	GANG_BALANCE("Commands.Gang.Balance", Type.COMMAND),
	GANG_MEMBERS_HEADER("Commands.Gang.Members.Header", Type.COMMAND),
	GANG_MEMBERS_ENTRY("Commands.Gang.Members.Entry", Type.OTHER),
	GANG_MONEY_DEPOSIT("Commands.Gang.Money.Add", Type.COMMAND),
	GANG_MONEY_WITHDRAW("Commands.Gang.Money.Take", Type.COMMAND),
	GANG_INVITE_PLAYER("Commands.Gang.Invite.Player", Type.COMMAND),
	GANG_INVITE_TARGET("Commands.Gang.Invite.Target", Type.COMMAND),
	GANG_INVITE_EXPIRES_ONLINE("Commands.Gang.Invite.Expires_Online", Type.COMMAND),
	GANG_INVITE_NO_EXPIRY("Commands.Gang.Invite.No_Expiry", Type.COMMAND),
	GANG_INVITE_ACCEPT("Commands.Gang.Invite.Accept", Type.COMMAND),
	GANG_INVITE_ALREADY_SENT("Information.Gang.Invite_Already_Sent", Type.INFORMATION),
	GANG_INVITE_ACCEPT_MULTIPLE("Commands.Gang.Invite.Accept_Multiple", Type.COMMAND),
	GANG_INVITE_CANCEL_MULTIPLE("Commands.Gang.Invite.Cancel.Multiple", Type.COMMAND),
	GANG_INVITE_NO_INVITE_FROM("Commands.Gang.Invite.No_Invite_From", Type.COMMAND),
	GANG_INVITE_PENDING_NONE("Commands.Gang.Invite.Pending.None", Type.COMMAND),
	GANG_INVITE_PENDING_HEADER("Commands.Gang.Invite.Pending.Header", Type.COMMAND),
	GANG_INVITE_PENDING_ENTRY("Commands.Gang.Invite.Pending.Entry", Type.COMMAND),
	GANG_INVITE_CANCEL_NONE("Commands.Gang.Invite.Cancel.None", Type.COMMAND),
	GANG_INVITE_CANCEL_SENDER("Commands.Gang.Invite.Cancel.Sender", Type.COMMAND),
	GANG_INVITE_CANCEL_TARGET("Commands.Gang.Invite.Cancel.Target", Type.COMMAND),
	GANG_PLAYER_JOINED("Commands.Gang.Invite.Joined", Type.COMMAND),
	GANG_LEAVE("Commands.Gang.Leave.Left", Type.COMMAND),
	GANG_PLAYER_LEFT("Commands.Gang.Leave.Broadcast", Type.COMMAND),
	GANG_TRANSFER_OWNERSHIP("Commands.Gang.Leave.Owner_Rank", Type.COMMAND),
	GANG_TRANSFER_REQUEST("Commands.Gang.Transfer.Request", Type.COMMAND),
	GANG_TRANSFER_PLAYER_SUCCESS("Commands.Gang.Transfer.Player_Success", Type.COMMAND),
	GANG_TRANSFER_TARGET_SUCCESS("Commands.Gang.Transfer.Target_Success", Type.COMMAND),
	GANG_TRANSFER_NO_PARENT("Commands.Gang.Transfer.No_Parent", Type.ERROR),
	GANG_CANNOT_ACT_SELF("Errors.Gang.Cannot_Act_Self", Type.ERROR),
	GANG_PROMOTE_PLAYER_SUCCESS("Commands.Gang.Promote.Player_Success", Type.COMMAND),
	GANG_PROMOTE_TARGET_SUCCESS("Commands.Gang.Promote.Target_Success", Type.COMMAND),
	GANG_PROMOTE_END("Commands.Gang.Promote.End", Type.COMMAND),
	GANG_DEMOTE_PLAYER_SUCCESS("Commands.Gang.Demote.Player_Success", Type.COMMAND),
	GANG_DEMOTE_TARGET_SUCCESS("Commands.Gang.Demote.Target_Success", Type.COMMAND),
	GANG_DEMOTE_END("Commands.Gang.Demote.End", Type.COMMAND),
	GANG_KICKED_TARGET("Commands.Gang.Leave.Kicked", Type.COMMAND),
	GANG_RENAME("Commands.Gang.Create.Rename", Type.COMMAND),
	GANG_ALLY_SEND_REQUEST("Commands.Gang.Ally.Send_Request", Type.COMMAND),
	GANG_ALLY_RECEIVE_REQUEST("Commands.Gang.Ally.Receive_Request", Type.COMMAND),
	GANG_ALLY_ACCEPT("Commands.Gang.Ally.Accept_Request", Type.COMMAND),
	GANG_ALLY_REJECT("Commands.Gang.Ally.Reject_Request", Type.COMMAND),
	GANG_ALLY_ABANDON("Commands.Gang.Ally.Abandon", Type.COMMAND),
	GANG_ALLY_ACCEPT_MULTIPLE("Commands.Gang.Ally.Accept_Multiple", Type.COMMAND),
	GANG_ALLY_REJECT_MULTIPLE("Commands.Gang.Ally.Reject_Multiple", Type.COMMAND),
	GANG_ALLY_NO_REQUEST_FROM("Commands.Gang.Ally.No_Request_From", Type.COMMAND),
	GANG_ALLY_PENDING_NONE("Commands.Gang.Ally.Pending.None", Type.COMMAND),
	GANG_ALLY_PENDING_HEADER("Commands.Gang.Ally.Pending.Header", Type.COMMAND),
	GANG_ALLY_PENDING_ENTRY("Commands.Gang.Ally.Pending.Entry", Type.COMMAND),
	GANG_ALLY_PENDING_CANCEL_NONE("Commands.Gang.Ally.Pending.Cancel.None", Type.COMMAND),
	GANG_ALLY_PENDING_CANCEL_SENDER("Commands.Gang.Ally.Pending.Cancel.Sender", Type.COMMAND),
	GANG_ALLY_PENDING_CANCEL_TARGET("Commands.Gang.Ally.Pending.Cancel.Target", Type.COMMAND),
	MAIL_PENDING_INVITES("Information.Mail.Pending_Invites.Header", Type.INFORMATION),
	MAIL_PENDING_INVITES_ENTRY("Information.Mail.Pending_Invites.Entry", Type.INFORMATION),
	MAIL_PENDING_ALLY_REQUESTS("Information.Mail.Pending_Ally_Requests.Header", Type.INFORMATION),
	MAIL_PENDING_ALLY_REQUESTS_ENTRY("Information.Mail.Pending_Ally_Requests.Entry", Type.INFORMATION),
	GANG_DISPLAY_SET("Commands.Gang.Display_Name.Set", Type.COMMAND),
	GANG_DISPLAY_REMOVED("Commands.Gang.Display_Name.Removed", Type.COMMAND),
	GANG_COLOR_SET("Commands.Gang.Color.Set", Type.COMMAND),
	GANG_COLOR_RESET("Commands.Gang.Color.Reset", Type.COMMAND),
	GANG_DESCRIPTION_CHANGE("Commands.Gang.Description.Change", Type.COMMAND),
	GANG_DESCRIPTION_NO_CHANGE("Commands.Gang.Description.Cancelled", Type.COMMAND),

	// commands - rank
	RANK_CREATED("Commands.Rank.Create.Created_Rank", Type.COMMAND),
	RANK_CREATE_CONFIRM("Commands.Rank.Create.Confirm_Timer", Type.COMMAND),
	RANK_REMOVED("Commands.Rank.Remove.Removed_Rank", Type.COMMAND),
	RANK_REMOVE_CONFIRM("Commands.Rank.Remove.Confirm_Timer", Type.COMMAND),
	RANK_REMOVE_IN_USE("Commands.Rank.Remove.In_Use", Type.ERROR),
	RANK_EXIST("Commands.Rank.Rank_Exists", Type.COMMAND),
	RANK_PERMISSION_ADD("Commands.Rank.Permission.Add", Type.COMMAND),
	RANK_PERMISSION_REMOVE("Commands.Rank.Permission.Remove", Type.COMMAND),
	RANK_LIST_PRIMARY("Commands.Rank.List.Primary", Type.COMMAND),
	RANK_LIST_SECONDARY("Commands.Rank.List.Secondary", Type.OTHER),
	RANK_INFO_PRIMARY("Commands.Rank.Info.Primary", Type.COMMAND),
	RANK_INFO_SECONDARY("Commands.Rank.Info.Secondary", Type.OTHER),
	RANK_PARENT_ADD("Commands.Rank.Parent.Add", Type.COMMAND),
	RANK_PARENT_REMOVE("Commands.Rank.Parent.Remove", Type.COMMAND),
	RANK_PERMISSION_EXISTS("Commands.Rank.Permission.Exists", Type.COMMAND),
	RANK_VAULT_GROUP_SET("Commands.Rank.VaultGroup.Set", Type.COMMAND),
	RANK_VAULT_GROUP_CLEARED("Commands.Rank.VaultGroup.Cleared", Type.COMMAND),
	RANK_VAULT_GROUP_INVALID("Commands.Rank.VaultGroup.Invalid", Type.ERROR),
	RANK_VAULT_GROUP_CURRENT("Commands.Rank.VaultGroup.Current", Type.COMMAND),
	RANK_VAULT_GROUP_NONE("Commands.Rank.VaultGroup.None", Type.COMMAND),
	VAULT_PERMISSION_NOT_AVAILABLE("Errors.Vault.Permission_Not_Available", Type.ERROR),

	// commands - bounty
	BOUNTY_CURRENT("Commands.Bounty.Current", Type.COMMAND),
	BOUNTY_INCREMENT("Commands.Bounty.Increment", Type.OTHER),
	BOUNTY_CLEAR("Commands.Bounty.Clear", Type.COMMAND),
	BOUNTY_LIFTED("Commands.Bounty.Lifted", Type.COMMAND),
	BOUNTY_PLAYER_LIFT("Commands.Bounty.Player_Lift", Type.COMMAND),
	BOUNTY_SET("Commands.Bounty.Bounty_Set", Type.COMMAND),
	BOUNTY_CLAIMED("Commands.Bounty.Claimed", Type.COMMAND),
	BOUNTY_PAID("Commands.Bounty.Paid", Type.COMMAND),
	BOUNTY_PAID_NOTICE("Commands.Bounty.Paid_Notice", Type.COMMAND),

	// commands - level
	LEVEL_EXP_ADD("Commands.Level.Experience.Add", Type.COMMAND),
	LEVEL_EXP_REMOVE("Commands.Level.Experience.Remove", Type.COMMAND),
	LEVEL_ADD("Commands.Level.Level.Add", Type.COMMAND),
	LEVEL_REMOVE("Commands.Level.Level.Remove", Type.COMMAND),
	LEVEL_NEXT("Commands.Level.Next", Type.COMMAND),

	// commands - waypoint
	WAYPOINT_CREATED("Commands.Waypoint.Create.Created_Waypoint", Type.COMMAND),
	WAYPOINT_CREATE_CONFIRM("Commands.Waypoint.Create.Confirm_Timer", Type.COMMAND),
	WAYPOINT_SELECTED("Commands.Waypoint.Select.Selected", Type.COMMAND),
	WAYPOINT_DESELECTED("Commands.Waypoint.Select.Deselected", Type.COMMAND),
	WAYPOINT_LIST_PRIMARY("Commands.Waypoint.List.Primary", Type.COMMAND),
	WAYPOINT_LIST_SECONDARY("Commands.Waypoint.List.Secondary", Type.COMMAND),
	WAYPOINT_CONFIGURATION_SUCCESS("Commands.Waypoint.Configuration.Updated", Type.COMMAND),
	WAYPOINT_TELEPORT("Commands.Waypoint.Teleportation.Sent", Type.COMMAND),
	WAYPOINT_TELEPORT_TIMER("Commands.Waypoint.Teleportation.Timer", Type.COMMAND),

	// errors - help
	COMMAND_HELP_EMPTY("Errors.Help.No_Entries", Type.ERROR),

	// errors - permissions
	COMMAND_NO_PERM("Errors.Permissions.Command", Type.ERROR),
	KIT_NO_PERM("Errors.Permissions.Kit", Type.ERROR),
	SPAWN_NO_PERM("Errors.Permissions.Spawn", Type.ERROR),
	WARP_NO_PERM("Errors.Permissions.Warp", Type.ERROR),
	SIGN_NO_PERM("Errors.Permissions.Sign", Type.ERROR),
	SIGN_BREAK_NO_PERM("Errors.Permissions.Sign_Break", Type.ERROR),
	OTHER_NO_PERM("Errors.Permissions.Other", Type.ERROR),

	// errors - player
	NOT_PLAYER("Errors.Player.Not_Player", Type.ERROR),
	PLAYER_NOT_FOUND("Errors.Player.Player_Not_Found", Type.ERROR),
	INVENTORY_FULL("Errors.Player.Inv_Full", Type.ERROR),

	// errors - kit
	KIT_NOT_FOUND("Errors.Kit.Not_Found", Type.ERROR),

	// errors - economy
	CANNOT_EXCEED_MAXIMUM("Errors.Economy.Cannot_Exceed_Max", Type.ERROR),
	CANNOT_TAKE_MORE_THAN_BALANCE("Errors.Economy.Cannot_Take_More_Than_Balance", Type.ERROR),
	CANNOT_TAKE_LESS_THAN_ZERO("Errors.Economy.Cannot_Take_Less_Than_Zero", Type.ERROR),
	BOUNTY_BELOW_MINIMUM("Errors.Bounty.Below_Minimum", Type.ERROR),
	BOUNTY_SELF_TARGET("Errors.Bounty.Self_Target", Type.ERROR),

	// errors - bank
	MUST_CREATE_BANK("Errors.Bank.Must_Create", Type.ERROR),
	CANNOT_CREATE_BANK("Errors.Bank.Cannot_Create", Type.ERROR),

	// errors - gang
	INVALID_GANG_NAME("Errors.Gang.Invalid_Name", Type.ERROR),
	MUST_CREATE_GANG("Errors.Gang.Must_Create", Type.ERROR),
	CANNOT_CREATE_GANG("Errors.Gang.Cannot_Create", Type.ERROR),
	NOT_OWNER("Errors.Gang.Not_Owner", Type.ERROR),
	DUPLICATE_GANG_NAME("Errors.Gang.Duplicate_Names", Type.ERROR),
	NO_GANG_INVITATION("Errors.Gang.No_Invite", Type.ERROR),
	GANG_SAME_RANK_ACTION("Errors.Gang.Same_Rank", Type.ERROR),
	GANG_HIGHER_RANK_ACTION("Errors.Gang.Higher_Rank", Type.ERROR),
	GANG_DOESNT_EXIST("Errors.Gang.Doesnt_Exist", Type.ERROR),

	// errors - rank
	INVALID_RANK("Errors.Rank.Invalid", Type.ERROR),
	INVALID_RANK_PERMISSION("Errors.Rank.Invalid_Permission", Type.ERROR),
	INVALID_RANK_PARENT("Errors.Rank.Invalid_Parent", Type.ERROR),
	RANK_PARENT_SAME("Errors.Rank.Parent_Same", Type.ERROR),
	RANK_PARENT_PLACED("Errors.Rank.Parent_Placed", Type.ERROR),

	// errors - teleportation
	LOCATION_NOT_FOUND("Errors.Teleportation.Location.Not_Found", Type.ERROR),
	WORLD_NOT_FOUND("Errors.Teleportation.World.Not_Found", Type.ERROR),

	// errors - bounty
	NO_BOUNTY("Errors.Bounty.No_Bounty", Type.ERROR),
	NO_USER_SET_BOUNTY("Errors.Bounty.User_Set_Bounty", Type.ERROR),
	NO_BOUNTY_SELF("Errors.Bounty.No_Bounty_Self", Type.ERROR),
	BOUNTY_PAY_NO_MONEY("Errors.Bounty.Pay_No_Money", Type.ERROR),

	// errors - waypoint
	INVALID_WAYPOINT("Errors.Waypoint.Invalid", Type.ERROR),
	NOT_SELECTED_WAYPOINT("Errors.Waypoint.Not_Selected", Type.ERROR),
	UNABLE_TELEPORT_WAYPOINT("Errors.Waypoint.Teleport_Issue", Type.ERROR),

	// errors - others
	CANNOT_BE_NULL("Errors.Cannot_Null", Type.ERROR),
	MUST_BE_NUMBERS("Errors.Must_Be_Numbers", Type.ERROR),
	DONT_USE_SYMBOL("Errors.Dont_Use_Symbol", Type.ERROR),

	// information - gang
	GANG_ALLIANCE_ALREADY_SENT("Information.Gang.Request_Already_Sent", Type.INFORMATION),
	ALREADY_ALLIED_GANG("Information.Gang.Already_Allied", Type.INFORMATION),
	KICKED_FROM_GANG("Information.Gang.Kicked", Type.INFORMATION),

	// kits
	KIT_RECEIVED("Kits.Received", Type.COMMAND),
	KIT_REMOVED("Kits.Removed", Type.COMMAND),
	KIT_INVALID("Kits.Invalid", Type.COMMAND),
	KIT_LIST_UNDEFINED("Kits.List_Undefined", Type.ERROR),

	// safe
	SAFE_CREATED("Safe.Created", Type.COMMAND),
	SAFE_REMOVED("Safe.Removed", Type.COMMAND),
	SAFE_ROBBED("Safe.Robbed", Type.PREFIX),
	SAFE_RESPAWNED("Safe.Respawned", Type.PREFIX),

	// wanted level
	WANTED("Wanted_Level.Wanted", Type.PREFIX),
	WANTED_INCREASED("Wanted_Level.Increased", Type.PREFIX),
	WANTED_DECREASED("Wanted_Level.Decreased", Type.PREFIX),
	NOT_WANTED("Wanted_Level.Not_Wanted", Type.PREFIX),
	WANTED_CLEARED("Wanted_Level.Cleared", Type.PREFIX),
	PAID_WANTED("Wanted_Level.Paid", Type.PREFIX),
	CONTACT_USED("Wanted_Level.Contact.Used", Type.PREFIX),
	CONTACT_SEEN("Wanted_Level.Contact.Seen", Type.PREFIX),
	CONTACT_COOLDOWN("Wanted_Level.Contact.Cooldown", Type.PREFIX),
	CONTACT_NOT_WANTED("Wanted_Level.Contact.Not_Wanted", Type.PREFIX),
	CONTACT_NO_MONEY("Wanted_Level.Contact.No_Money", Type.PREFIX),
	CONTACT_DISABLED("Wanted_Level.Contact.Disabled", Type.PREFIX),

	// level
	LEVEL_STATS("Level.Stats", Type.OTHER, true),
	LEVEL_METER_BAR("Level.Meter.Bar", Type.NO_CHANGE),
	LEVEL_COMPLETE_COLOR("Level.Meter.Complete_Color", Type.NO_CHANGE),
	LEVEL_INCOMPLETE_COLOR("Level.Meter.Incomplete_Color", Type.NO_CHANGE),
	LEVEL_UP_PLAYER("Level.Level_Up.Player", Type.PREFIX),
	LEVEL_UP_GANG("Level.Level_Up.Gang", Type.PREFIX),

	// waypoint
	WAYPOINT_TELEPORT_COOLDOWN("Waypoint.Cooldown", Type.OTHER),
	WAYPOINT_TELEPORT_CANCELLED("Waypoint.Cancelled_Teleport", Type.OTHER),

	// signs
	SIGN_CREATED("Signs.Created", Type.COMMAND),
	SIGN_CREATION_FAILED("Signs.Creation_Failed", Type.ERROR),
	SIGN_INVALID("Signs.Invalid", Type.ERROR),
	SIGN_POSTER_TITLE("Signs.Poster.Title", Type.NO_CHANGE),
	SIGN_BOUNTY_VIEW_TITLE("Signs.Bounty.View_Title", Type.NO_CHANGE),
	SIGN_BULK_CONFIRM_EXPIRED("Signs.Bulk.Confirm_Expired", Type.ERROR),
	SIGN_BULK_CONFIRM_REQUEST("Signs.Bulk.Confirm_Request", Type.COMMAND),
	SIGN_BULK_EXPIRED("Signs.Bulk.Expired", Type.ERROR),
	SIGN_BULK_CANCELLED("Signs.Bulk.Cancelled", Type.ERROR),
	SIGN_BOUNTY_VIEW_OPENED("Signs.Bounty.View_Opened", Type.NO_CHANGE),
	SIGN_POSTER_OPENED("Signs.Poster.Opened", Type.NO_CHANGE),

	// shop framework (reusable across any shop integration)
	SHOP_PURCHASE_SUCCESS("Commands.Shop.Purchase.Success", Type.COMMAND),
	SHOP_PURCHASE_STACK_SUCCESS("Commands.Shop.Purchase.Stack_Success", Type.COMMAND),
	SHOP_PURCHASE_INSUFFICIENT_FUNDS("Errors.Shop.Purchase.Insufficient_Funds", Type.ERROR),
	SHOP_PURCHASE_ECONOMY_ERROR("Errors.Shop.Purchase.Economy_Error", Type.ERROR),
	SHOP_PURCHASE_INVENTORY_FULL("Errors.Shop.Purchase.Inventory_Full", Type.ERROR),
	SHOP_BARTER_SUCCESS("Commands.Shop.Barter.Success", Type.COMMAND),
	SHOP_BARTER_MISSING_ITEMS("Errors.Shop.Barter.Missing_Items", Type.ERROR),
	SHOP_BARTER_INSUFFICIENT_VALUE("Errors.Shop.Barter.Insufficient_Value", Type.ERROR),
	SHOP_BARTER_NOT_ALLOWED("Errors.Shop.Barter.Not_Allowed", Type.ERROR),
	SHOP_NOT_DEFINED("Errors.Shop.Not_Defined", Type.ERROR),
	SHOP_SAVED("Commands.Shop.Saved", Type.COMMAND),
	SHOP_ADMIN_ENTRY_ADDED("Commands.Shop.Admin.Entry_Added", Type.COMMAND),
	SHOP_ADMIN_ENTRY_REMOVED("Commands.Shop.Admin.Entry_Removed", Type.COMMAND),
	SHOP_ADMIN_CATEGORY_CREATED("Commands.Shop.Admin.Category_Created", Type.COMMAND),
	SHOP_ADMIN_CATEGORY_REMOVED("Commands.Shop.Admin.Category_Removed", Type.COMMAND),
	SHOP_SELL_SUCCESS("Commands.Shop.Sell.Success", Type.COMMAND),
	SHOP_SELL_NOTHING_VALUED("Errors.Shop.Sell.Nothing_Valued", Type.ERROR),
	SHOP_SELL_ECONOMY_ERROR("Errors.Shop.Sell.Economy_Error", Type.ERROR),

	// trader (trader NPC feature)
	TRADER_TIP_SUCCESS("Commands.Trader.Tip.Success", Type.COMMAND),
	TRADER_TIP_INSUFFICIENT_FUNDS("Errors.Trader.Tip.Insufficient_Funds", Type.ERROR),
	TRADER_TRAIT_INVALID("Errors.Trader.Trait.Invalid", Type.ERROR),
	TRADER_SHOP_MISSING("Errors.Trader.Shop.Missing", Type.ERROR),
	TRADER_TRAIT_MISSING("Errors.Trader.Trait.Missing", Type.ERROR),

	// detainment (cops-n-crooks cuff → jail → release flow)
	DETAINMENT_HANDCUFFED_TITLE("Cops_N_Crooks.Detainment.Handcuffed.Title", Type.OTHER),
	DETAINMENT_HANDCUFFED_SUBTITLE("Cops_N_Crooks.Detainment.Handcuffed.Subtitle", Type.OTHER),
	DETAINMENT_HANDCUFFED_ACTION_BAR("Cops_N_Crooks.Detainment.Handcuffed.Action_Bar", Type.OTHER),
	DETAINMENT_JAILED_TITLE("Cops_N_Crooks.Detainment.Jailed.Title", Type.OTHER),
	DETAINMENT_JAILED_SUBTITLE("Cops_N_Crooks.Detainment.Jailed.Subtitle", Type.OTHER),
	DETAINMENT_JAILED_ACTION_BAR("Cops_N_Crooks.Detainment.Jailed.Action_Bar", Type.OTHER),
	DETAINMENT_RELEASED_TITLE("Cops_N_Crooks.Detainment.Released.Title", Type.OTHER),
	DETAINMENT_RELEASED_SUBTITLE("Cops_N_Crooks.Detainment.Released.Subtitle", Type.OTHER),
	DETAINMENT_CUFFING_TITLE("Cops_N_Crooks.Detainment.Cuffing.Title", Type.OTHER),
	DETAINMENT_CUFFING_SUBTITLE("Cops_N_Crooks.Detainment.Cuffing.Subtitle", Type.OTHER),
	DETAINMENT_CUFFED_TITLE("Cops_N_Crooks.Detainment.Cuffed.Title", Type.OTHER),
	DETAINMENT_CUFFED_SUBTITLE("Cops_N_Crooks.Detainment.Cuffed.Subtitle", Type.OTHER),
	DETAINMENT_HANDCUFFED_TICK("Cops_N_Crooks.Detainment.Restraint_Tick.Handcuffed", Type.OTHER),
	DETAINMENT_JAILED_TICK("Cops_N_Crooks.Detainment.Restraint_Tick.Jailed", Type.OTHER),
	DETAINMENT_TRANSIT_STARTING_ACTION_BAR("Cops_N_Crooks.Detainment.Transit.Starting_Action_Bar", Type.OTHER),
	DETAINMENT_TRANSIT_COMMITTED_TITLE("Cops_N_Crooks.Detainment.Transit.Committed_Title", Type.OTHER),
	DETAINMENT_TRANSIT_COMMITTED_SUBTITLE("Cops_N_Crooks.Detainment.Transit.Committed_Subtitle", Type.OTHER),
	DETAINMENT_HANDCUFF_BRIBE_GUI_TITLE("Cops_N_Crooks.Detainment.Handcuff_Bribe.Gui_Title", Type.OTHER),
	DETAINMENT_HANDCUFF_BRIBE_BUTTON_LABEL("Cops_N_Crooks.Detainment.Handcuff_Bribe.Button_Label", Type.OTHER),
	DETAINMENT_HANDCUFF_BRIBE_BUTTON_LORE("Cops_N_Crooks.Detainment.Handcuff_Bribe.Button_Lore", Type.OTHER),
	DETAINMENT_HANDCUFF_BRIBE_SUCCESS_TITLE("Cops_N_Crooks.Detainment.Handcuff_Bribe.Success_Title", Type.OTHER),
	DETAINMENT_HANDCUFF_BRIBE_SUCCESS_SUBTITLE("Cops_N_Crooks.Detainment.Handcuff_Bribe.Success_Subtitle", Type.OTHER),
	DETAINMENT_HANDCUFF_BRIBE_INSUFFICIENT("Cops_N_Crooks.Detainment.Handcuff_Bribe.Insufficient", Type.ERROR),
	DETAINMENT_PAPERWORK_ITEM_NAME("Cops_N_Crooks.Detainment.Paperwork.Item_Name", Type.OTHER),
	DETAINMENT_PAPERWORK_ITEM_LORE("Cops_N_Crooks.Detainment.Paperwork.Item_Lore", Type.OTHER),
	DETAINMENT_PAPERWORK_GUI_TITLE("Cops_N_Crooks.Detainment.Paperwork.Gui_Title", Type.OTHER),
	DETAINMENT_PAPERWORK_BAIL_LABEL("Cops_N_Crooks.Detainment.Paperwork.Bail_Label", Type.OTHER),
	DETAINMENT_PAPERWORK_BAIL_LORE("Cops_N_Crooks.Detainment.Paperwork.Bail_Lore", Type.OTHER),
	DETAINMENT_PAPERWORK_BRIBE_LABEL("Cops_N_Crooks.Detainment.Paperwork.Bribe_Label", Type.OTHER),
	DETAINMENT_PAPERWORK_BRIBE_LORE("Cops_N_Crooks.Detainment.Paperwork.Bribe_Lore", Type.OTHER),
	DETAINMENT_PAPERWORK_SENTENCE_LABEL("Cops_N_Crooks.Detainment.Paperwork.Sentence_Label", Type.OTHER),
	DETAINMENT_PAPERWORK_SENTENCE_LORE("Cops_N_Crooks.Detainment.Paperwork.Sentence_Lore", Type.OTHER),
	DETAINMENT_PAPERWORK_INFO_LABEL("Cops_N_Crooks.Detainment.Paperwork.Info_Label", Type.OTHER),
	DETAINMENT_PAPERWORK_INFO_LORE("Cops_N_Crooks.Detainment.Paperwork.Info_Lore", Type.OTHER),
	DETAINMENT_BAIL_SUCCESS("Cops_N_Crooks.Detainment.Bail.Success", Type.INFORMATION),
	DETAINMENT_BAIL_INSUFFICIENT("Cops_N_Crooks.Detainment.Bail.Insufficient", Type.ERROR),
	DETAINMENT_JAIL_BRIBE_SUCCESS("Cops_N_Crooks.Detainment.Jail_Bribe.Success", Type.INFORMATION),
	DETAINMENT_JAIL_BRIBE_FAIL("Cops_N_Crooks.Detainment.Jail_Bribe.Fail", Type.ERROR),
	DETAINMENT_JAIL_BRIBE_INSUFFICIENT("Cops_N_Crooks.Detainment.Jail_Bribe.Insufficient", Type.ERROR),
	DETAINMENT_SENTENCE_TICK_ACTION_BAR("Cops_N_Crooks.Detainment.Sentence.Tick_Action_Bar", Type.OTHER),
	DETAINMENT_SENTENCE_COMPLETE_TITLE("Cops_N_Crooks.Detainment.Sentence.Complete_Title", Type.OTHER),
	DETAINMENT_SENTENCE_COMPLETE_SUBTITLE("Cops_N_Crooks.Detainment.Sentence.Complete_Subtitle", Type.OTHER),
	DETAINMENT_BREAK_FREE_PROGRESS("Cops_N_Crooks.Detainment.Break_Free.Progress_Action_Bar", Type.OTHER),
	DETAINMENT_BREAK_FREE_SUCCESS_TITLE("Cops_N_Crooks.Detainment.Break_Free.Success_Title", Type.OTHER),
	DETAINMENT_BREAK_FREE_SUCCESS_SUBTITLE("Cops_N_Crooks.Detainment.Break_Free.Success_Subtitle", Type.OTHER),

	// gadgets - car
	CAR_NO_PERMISSION("Gadgets.Car.No_Permission", Type.ERROR),
	CAR_ALREADY_DRIVING("Gadgets.Car.Already_Driving", Type.ERROR),
	CAR_FUEL_CAN_EMPTY("Gadgets.Car.Refuel.Fuel_Can_Empty", Type.OTHER),
	CAR_FUEL_TANK_FULL("Gadgets.Car.Refuel.Tank_Full", Type.OTHER),
	CAR_REFUEL_FAILED("Gadgets.Car.Refuel.Failed", Type.OTHER),

	// death (respawn prompt)
	DEATH_RESPAWN_WASTED_PREFIX("Death.Respawn.Wasted_Prefix", Type.OTHER),
	DEATH_RESPAWN_BUTTON("Death.Respawn.Click_Button", Type.OTHER),
	DEATH_GLOBAL("Death.Global", Type.OTHER, true),
	DEATH_WARD_BILL("Death.Ward_Bill", Type.OTHER),
	DEATH_HOSPITAL_SHIELD("Death.Hospital_Shield", Type.PREFIX),

	// commands - update
	UPDATE_AVAILABLE("Commands.Update.Available", Type.COMMAND),
	UPDATE_LATEST("Commands.Update.Latest", Type.COMMAND),
	UPDATE_ALREADY_LATEST("Commands.Update.Already_Latest", Type.COMMAND),
	UPDATE_DOWNLOADING("Commands.Update.Downloading", Type.COMMAND),
	UPDATE_DOWNLOAD_SUCCESS("Commands.Update.Success", Type.COMMAND),
	UPDATE_DOWNLOAD_FAILED("Commands.Update.Failed", Type.COMMAND),

	// commands - runtime modules
	MODULE_LIST_HEADER("Commands.Module.List_Header", Type.COMMAND),
	MODULE_LIST_ENTRY("Commands.Module.List_Entry", Type.COMMAND),
	MODULE_LIST_ENTRY_PENDING("Commands.Module.List_Entry_Pending", Type.COMMAND),
	MODULE_LIST_EMPTY("Commands.Module.List_Empty", Type.COMMAND),
	MODULE_FAULT_HEADER("Commands.Module.Fault_Header", Type.COMMAND),
	MODULE_FAULT_ENTRY("Commands.Module.Fault_Entry", Type.COMMAND),
	MODULE_UNKNOWN("Commands.Module.Unknown", Type.COMMAND),
	MODULE_INSTALL_USAGE("Commands.Module.Install_Usage", Type.COMMAND),
	MODULE_INSTALL_STARTED("Commands.Module.Install_Started", Type.COMMAND),
	MODULE_INSTALL_FAILED("Commands.Module.Install_Failed", Type.COMMAND),
	MODULE_INSTALL_NO_VERSION("Commands.Module.Install_No_Version", Type.COMMAND),
	MODULE_INSTALLED("Commands.Module.Installed", Type.COMMAND),
	MODULE_NOT_A_MODULE("Commands.Module.Not_A_Module", Type.COMMAND),
	MODULE_INCOMPATIBLE("Commands.Module.Incompatible", Type.COMMAND),
	MODULE_MISSING_DEPEND("Commands.Module.Missing_Depend", Type.COMMAND),
	MODULE_MISSING_PLUGIN("Commands.Module.Missing_Plugin", Type.COMMAND),
	MODULE_UPDATE_AVAILABLE("Commands.Module.Update_Available", Type.COMMAND),
	MODULE_UP_TO_DATE("Commands.Module.Up_To_Date", Type.COMMAND),
	MODULE_ALL_UP_TO_DATE("Commands.Module.All_Up_To_Date", Type.COMMAND),
	MODULE_UPDATE_SKIPPED("Commands.Module.Update_Skipped", Type.COMMAND),
	MODULE_RESTART_REQUIRED("Commands.Module.Restart_Required", Type.COMMAND),
	MODULE_DOWNLOAD_FAILED("Commands.Module.Download_Failed", Type.COMMAND),
	MODULE_REMOVE_MARKED("Commands.Module.Remove_Marked", Type.COMMAND),
	MODULE_REMOVE_FAILED("Commands.Module.Remove_Failed", Type.COMMAND),
	MODULE_REMOVE_DEPENDANTS_WARNING("Commands.Module.Remove_Dependants_Warning", Type.COMMAND),

	// commands - fuel
	FUEL_CAPACITY_INCREASED("Commands.Fuel.Capacity_Increased", Type.COMMAND),
	FUEL_CAPACITY_DECREASED("Commands.Fuel.Capacity_Decreased", Type.COMMAND),
	FUEL_REFUELED_FULL("Commands.Fuel.Refueled_Full", Type.COMMAND),
	FUEL_REFUELED_AMOUNT("Commands.Fuel.Refueled_Amount", Type.COMMAND),
	FUEL_DEFUELED_FULL("Commands.Fuel.Defueled_Full", Type.COMMAND),
	FUEL_DEFUELED_AMOUNT("Commands.Fuel.Defueled_Amount", Type.COMMAND),
	FUEL_NO_CAPACITY("Fuel.No_Capacity", Type.PREFIX),
	FUEL_AMOUNT_INVALID("Fuel.Amount_Invalid", Type.PREFIX),

	// commands - furniture
	FURNITURE_PLACED("Commands.Furniture.Placed", Type.COMMAND),
	FURNITURE_REMOVED("Commands.Furniture.Removed", Type.COMMAND),
	FURNITURE_UNKNOWN_MODEL("Errors.Furniture.Unknown_Model", Type.ERROR),
	FURNITURE_LOOK_AT_BLOCK("Errors.Furniture.Look_At_Block", Type.ERROR),
	FURNITURE_UNSUPPORTED("Errors.Furniture.Unsupported", Type.ERROR),
	FURNITURE_PLACE_FAILED("Errors.Furniture.Place_Failed", Type.ERROR),
	FURNITURE_NOTHING_NEAR("Errors.Furniture.Nothing_Near", Type.ERROR),
	FURNITURE_LIST_LINE("Commands.Furniture.List_Line", Type.OTHER),
	FURNITURE_STATE_DRAWN("Commands.Furniture.State.Drawn", Type.OTHER),
	FURNITURE_STATE_MODEL_MISSING("Commands.Furniture.State.Model_Missing", Type.OTHER),
	FURNITURE_STATE_WORLD_NOT_LOADED("Commands.Furniture.State.World_Not_Loaded", Type.OTHER),
	FURNITURE_STATE_NOT_DRAWN("Commands.Furniture.State.Not_Drawn", Type.OTHER),
	FURNITURE_LIST_EMPTY("Errors.Furniture.List_Empty", Type.ERROR),
	FURNITURE_ID_TOO_SHORT("Errors.Furniture.Id_Too_Short", Type.ERROR),
	FURNITURE_ID_UNKNOWN("Errors.Furniture.Id_Unknown", Type.ERROR),
	FURNITURE_ID_AMBIGUOUS("Errors.Furniture.Id_Ambiguous", Type.ERROR),

	// commands - cuff
	CUFF_HANDCUFFED("Commands.Cuff.Handcuffed", Type.COMMAND),
	CUFF_RELEASED("Commands.Cuff.Released", Type.COMMAND),
	CUFF_ALREADY_CUFFED("Errors.Cuff.Already_Cuffed", Type.ERROR),
	CUFF_NOT_CUFFED("Errors.Cuff.Not_Cuffed", Type.ERROR),

	// commands - jail
	JAIL_THROWN("Commands.Jail.Thrown", Type.COMMAND),
	JAIL_CREATED("Commands.Jail.Created", Type.COMMAND),
	JAIL_REMOVED("Commands.Jail.Removed", Type.COMMAND),
	JAIL_RELEASED("Commands.Jail.Released", Type.COMMAND),
	JAIL_EXIT_SET("Commands.Jail.Exit_Set", Type.COMMAND),
	JAIL_EXIT_SET_GLOBAL("Commands.Jail.Exit_Set_Global", Type.COMMAND),
	JAIL_TELEPORTED("Commands.Jail.Teleported", Type.COMMAND),
	JAIL_LIST_HEADER("Jail.List_Header", Type.PREFIX),
	JAIL_LIST_EMPTY("Jail.List_Empty", Type.PREFIX),
	JAIL_NO_EMPTY("Errors.Jail.No_Empty", Type.ERROR),
	JAIL_ALREADY_JAILED("Errors.Jail.Already_Jailed", Type.ERROR),
	JAIL_NOT_JAILED("Errors.Jail.Not_Jailed", Type.ERROR),
	JAIL_EXISTS_NEARBY("Errors.Jail.Exists_Nearby", Type.ERROR),

	// commands - cops
	COP_LIST_NONE("Commands.Cop.No_Chased", Type.COMMAND),
	COP_TARGET_NOT_CHASED("Commands.Cop.Target_Not_Chased", Type.COMMAND),
	COP_SPAWNER_SET("Commands.Cop.Spawner.Set", Type.COMMAND),
	COP_SPAWNER_REMOVED("Commands.Cop.Spawner.Removed", Type.COMMAND),
	COP_SPAWNER_TELEPORTED("Commands.Cop.Spawner.Teleported", Type.COMMAND),
	COP_SPAWNER_LIST_HEADER("Cop.Spawner_List_Header", Type.PREFIX),
	COP_SPAWNER_LIST_EMPTY("Cop.Spawner_List_Empty", Type.PREFIX),

	// commands - car
	CAR_GAVE("Commands.Car.Gave", Type.COMMAND),
	CAR_LIST_HEADER("Commands.Car.List_Header", Type.COMMAND),
	CAR_INVALID("Gadgets.Car.Invalid", Type.PREFIX),
	CAR_NOT_A_CAR("Gadgets.Car.Not_A_Car", Type.PREFIX),
	CAR_NOT_REGISTERED("Gadgets.Car.Not_Registered", Type.PREFIX),

	// commands - civilians: moved to the civilians module's own npc/civilian_messages.yml (WS6 G3 worked example,
	// CivilianMessages/LocalizedModuleYaml) — no longer in gangland-api.

	// commands - shop (admin)
	SHOP_REMOVED("Commands.Shop.Removed", Type.COMMAND),
	SHOP_LIST_EMPTY("Commands.Shop.List_Empty", Type.COMMAND),
	SHOP_CREATED("Commands.Shop.Created", Type.COMMAND),
	SHOP_TITLE_SET("Commands.Shop.Title_Set", Type.COMMAND),
	SHOP_ALREADY_EXISTS("Errors.Shop.Already_Exists", Type.ERROR),
	SHOP_CREATE_FAILED("Errors.Shop.Create_Failed", Type.ERROR),
	SHOP_REMOVE_UNTRACKED("Errors.Shop.Untracked", Type.ERROR),
	SHOP_REMOVE_FAILED("Errors.Shop.Remove_Failed", Type.ERROR),
	SHOP_ONLY_PLAYERS("Errors.Shop.Only_Players", Type.ERROR),
	SHOP_TITLE_EMPTY("Errors.Shop.Title_Empty", Type.ERROR),
	SHOP_KEY_INVALID("Errors.Shop.Key_Invalid", Type.ERROR),

	// commands - trader (admin)
	TRADER_REMOVED("Commands.Trader.Removed", Type.COMMAND),
	TRADER_RENAMED("Commands.Trader.Renamed", Type.COMMAND),
	TRADER_SHOP_CHANGED("Commands.Trader.Shop_Changed", Type.COMMAND),
	TRADER_TRAIT_CHANGED("Commands.Trader.Trait_Changed", Type.COMMAND),
	TRADER_NAME_EMPTY("Errors.Trader.Name_Empty", Type.ERROR),
	TRADER_LOOK_AT("Errors.Trader.Look_At", Type.ERROR),
	TRADER_NOT_A_TRADER("Errors.Trader.Not_Trader", Type.ERROR),

	// commands - items (unique / wearable)
	ITEM_UNIQUE_GAVE("Commands.Item.Unique.Gave", Type.COMMAND),
	ITEM_UNIQUE_LIST_HEADER("Commands.Item.Unique.List_Header", Type.COMMAND),
	ITEM_UNIQUE_INVALID("Item.Unique.Invalid", Type.PREFIX),
	ITEM_UNIQUE_NOT_REGISTERED("Item.Unique.Not_Registered", Type.PREFIX),
	ITEM_UNIQUE_NOT_UNIQUE("Item.Unique.Not_Unique", Type.PREFIX),
	ITEM_WEARABLE_GAVE("Commands.Item.Wearable.Gave", Type.COMMAND),
	ITEM_WEARABLE_LIST_HEADER("Commands.Item.Wearable.List_Header", Type.COMMAND),
	ITEM_WEARABLE_INVALID("Item.Wearable.Invalid", Type.PREFIX),
	ITEM_WEARABLE_NOT_REGISTERED("Item.Wearable.Not_Registered", Type.PREFIX),
	ITEM_WEARABLE_NOT_WEARABLE("Item.Wearable.Not_Wearable", Type.PREFIX),

	// commands - waypoint (extras)
	WAYPOINT_LIST_HEADER("Waypoint.List_Header", Type.PREFIX),
	WAYPOINT_LIST_EMPTY("Waypoint.List_Empty", Type.PREFIX),
	WAYPOINT_DELETED("Commands.Waypoint.Deleted", Type.COMMAND),
	WAYPOINT_TYPE_INVALID_HEADER("Errors.Waypoint.Invalid_Type_Header", Type.ERROR),

	// commands - wanted / balance
	WANTED_STATUS_HEADER("Commands.Wanted.Status_Header", Type.COMMAND),
	BALANCE_REGISTERED_ONLY("Information.Balance.Registered_Only", Type.INFORMATION),

	// errors - argument framework
	ARGUMENT_NOT_IMPLEMENTED("Errors.Argument.Not_Implemented", Type.ERROR),
	ARGUMENT_CONFIRM_REQUIRED("Errors.Argument.Confirm_Required", Type.ERROR),
	ARGUMENT_CONFIRM_HINT("Information.Argument.Confirm_Hint", Type.INFORMATION),

	// commands - permissions inspector
	PERMISSION_OVERVIEW_HEADER("Commands.Permissions.Overview_Header", Type.COMMAND),
	PERMISSION_OVERVIEW_CATEGORY("Commands.Permissions.Overview_Category", Type.COMMAND),
	PERMISSION_REGISTERED("Commands.Permissions.Registered", Type.COMMAND),
	PERMISSION_DRIFT("Commands.Permissions.Drift", Type.COMMAND),
	PERMISSION_NOT_FOUND("Errors.Permissions.Not_Found", Type.ERROR),
	PERMISSION_LIST_EMPTY("Errors.Permissions.List_Empty", Type.ERROR),
	PERMISSION_PAGE_OUT_OF_RANGE("Errors.Permissions.Page_Out_Of_Range", Type.ERROR),

	// commands - turf
	TURF_ENTER_OWNED("Commands.Turf.Enter.Owned", Type.OTHER),
	TURF_ENTER_UNCLAIMED("Commands.Turf.Enter.Unclaimed", Type.OTHER),
	TURF_ENTER_CONTESTING_CLAIM("Commands.Turf.Enter.Contesting_Claim", Type.OTHER),
	TURF_ENTER_CONTESTING_CONSOLIDATE("Commands.Turf.Enter.Contesting_Consolidate", Type.OTHER),
	TURF_EXIT("Commands.Turf.Exit", Type.OTHER),
	TURF_TITLE("Commands.Turf.Enter.Title", Type.OTHER),
	TURF_SUBTITLE_OWNED("Commands.Turf.Enter.Subtitle_Owned", Type.OTHER),
	TURF_SUBTITLE_UNCLAIMED("Commands.Turf.Enter.Subtitle_Unclaimed", Type.OTHER),
	TURF_SUBTITLE_CONTESTING_CLAIM("Commands.Turf.Enter.Subtitle_Contesting_Claim", Type.OTHER),
	TURF_SUBTITLE_CONTESTING_CONSOLIDATE("Commands.Turf.Enter.Subtitle_Contesting_Consolidate", Type.OTHER),
	TURF_PRESENCE_OWNED("Commands.Turf.Presence.Owned", Type.OTHER),
	TURF_PRESENCE_UNCLAIMED("Commands.Turf.Presence.Unclaimed", Type.OTHER),
	TURF_BLOCKED_COOLDOWN("Information.Turf.Blocked.Cooldown", Type.INFORMATION),
	TURF_BLOCKED_PROTECTED("Information.Turf.Blocked.Protected", Type.INFORMATION),
	TURF_INCOME_SUCCESS("Commands.Turf.Income.Success", Type.COMMAND),
	TURF_INCOME_INVALID("Errors.Turf.Income.Invalid", Type.ERROR),
	TURF_POWERUPNPC_SET("Commands.Turf.PowerupNpc.Set", Type.COMMAND),
	TURF_POWERUPNPC_REMOVED("Commands.Turf.PowerupNpc.Removed", Type.COMMAND),
	TURF_GARRISON_VIEW("Commands.Turf.Garrison.View", Type.OTHER),
	TURF_GARRISON_SET("Commands.Turf.Garrison.Set", Type.COMMAND),
	TURF_GARRISON_INVALID("Errors.Turf.Garrison.Invalid", Type.ERROR),
	TURF_BUFF_LIST_EMPTY("Commands.Turf.Buff.List_Empty", Type.OTHER),
	TURF_BUFF_LIST_HEADER("Commands.Turf.Buff.List_Header", Type.OTHER),
	TURF_BUFF_LIST_ROW("Commands.Turf.Buff.List_Row", Type.OTHER),
	TURF_BUFF_ACTIVATED("Commands.Turf.Buff.Activated", Type.COMMAND),
	TURF_BOSSBAR_TITLE("Commands.Turf.Capture.BossBar_Title", Type.OTHER),
	TURF_BOSSBAR_TITLE_UNCLAIMED("Commands.Turf.Capture.Unclaimed_Bossbar_Title", Type.OTHER),
	TURF_COOLDOWN_ACTIONBAR("Commands.Turf.Capture.Cooldown_Actionbar", Type.OTHER),
	TURF_CAPTURED_BROADCAST("Commands.Turf.Capture.Captured_Broadcast", Type.INFORMATION),
	TURF_WAND_GIVEN("Commands.Turf.Wand.Given", Type.COMMAND),
	TURF_POS_SET("Commands.Turf.Wand.Pos_Set", Type.COMMAND),
	TURF_CREATE_SUCCESS("Commands.Turf.Create.Success", Type.COMMAND),
	TURF_DELETE_SUCCESS("Commands.Turf.Delete.Success", Type.COMMAND),
	TURF_SETOWNER_SUCCESS("Commands.Turf.SetOwner.Success", Type.COMMAND),
	TURF_SETOWNER_CLEARED("Commands.Turf.SetOwner.Cleared", Type.COMMAND),
	TURF_SELECTED("Commands.Turf.Select.Success", Type.COMMAND),
	TURF_TP_SUCCESS("Commands.Turf.Tp.Success", Type.COMMAND),
	TURF_SHOW_STARTED("Commands.Turf.Show.Started", Type.COMMAND),
	TURF_INFO_HEADER("Commands.Turf.Info.Header", Type.COMMAND),
	TURF_INFO_OWNER("Commands.Turf.Info.Owner", Type.OTHER),
	TURF_INFO_REGION("Commands.Turf.Info.Region", Type.OTHER),
	TURF_INFO_INCOME("Commands.Turf.Info.Income", Type.OTHER),
	TURF_INFO_STATE("Commands.Turf.Info.State", Type.OTHER),
	TURF_LIST_HEADER("Commands.Turf.List.Header", Type.COMMAND),
	TURF_LIST_ROW("Commands.Turf.List.Row", Type.OTHER),
	TURF_LIST_EMPTY("Commands.Turf.List.Empty", Type.COMMAND),
	TURF_STATUS_IDLE("Commands.Turf.Status.Idle", Type.COMMAND),
	TURF_STATUS_CONTESTING("Commands.Turf.Status.Contesting", Type.COMMAND),
	TURF_STATUS_COOLDOWN("Commands.Turf.Status.Cooldown", Type.COMMAND),

	// information - turf
	TURF_CONTEST_START_DEFENDER("Information.Turf.Contest_Start_Defender", Type.INFORMATION),
	TURF_CONTEST_HALF_DEFENDER("Information.Turf.Contest_Half_Defender", Type.INFORMATION),

	// errors - turf
	TURF_CREATE_FAIL_OVERLAP("Errors.Turf.Create.Overlap", Type.ERROR),
	TURF_CREATE_FAIL_NO_SELECTION("Errors.Turf.Create.No_Selection", Type.ERROR),
	TURF_CREATE_FAIL_CROSS_WORLD("Errors.Turf.Create.Cross_World", Type.ERROR),
	TURF_CREATE_FAIL_ID_TAKEN("Errors.Turf.Create.Id_Taken", Type.ERROR),
	TURF_NOT_FOUND("Errors.Turf.Not_Found", Type.ERROR),
	TURF_NOT_INSIDE("Errors.Turf.Not_Inside", Type.ERROR),
	TURF_GANG_NOT_FOUND("Errors.Turf.Gang_Not_Found", Type.ERROR),
	TURF_NO_GANG("Errors.Turf.No_Gang", Type.ERROR),
	TURF_NO_ACTIVE("Errors.Turf.No_Active", Type.ERROR),
	USER_DATA_LOAD_FAILED("Errors.User.Data_Load_Failed", Type.OTHER),
	;

	private static MessageProvider provider;

	private final String path;
	private final Type   type;

	private boolean isList;

	Messages(String path, Type type) {
		this.path   = path;
		this.type   = type;
		this.isList = false;
	}

	Messages(String path, Type type, boolean isList) {
		this(path, type);
		this.isList = isList;
	}

	/**
	 * Single static seam wired once at startup by {@code LanguageLoader} / {@code FileConfig.languageLoader(...)}. The
	 * provider is a proper bean, so other code paths that want typed access can inject {@link MessageProvider} directly
	 * instead of going through the enum.
	 */
	public static void init(MessageProvider messageProvider) {
		provider = messageProvider;

		// WS6 G3: the 12 CIVILIAN_* constants (Commands.Civilian.*, Civilian.Spawner_List_Header) moved to the
		// civilians module's own npc/civilian_messages.yml. A leftover Commands.Civilian: block in
		// message_<lang>.yml is silent dead weight the same way Trader:/Banker:/Loot_Chest: were in settings.yml —
		// reuse the same targeted warning (generalized to accept a source file other than settings.yml).
		Settings.warnIfLegacyShopBlockPresent(provider.getString("Commands.Civilian.List_Empty") != null, "Civilian",
		                                      "npc/civilian_messages.yml", "civilians", "message_<lang>.yml");
	}

	/**
	 * Walks every declared enum entry and returns the paths that are absent from {@code yaml}. Call after loading the
	 * language file so the admin sees exactly which keys the plugin expected but didn't find (e.g. a typo that renamed
	 * {@code Normal.Prefix} to {@code Normal.prefix}).
	 */
	public static List<String> findMissingPaths(YamlConfiguration yaml) {
		List<String> missing = new ArrayList<>();

		for (Messages entry : values()) {
			if (!yaml.contains(entry.path)) missing.add(entry.path);
		}

		return missing;
	}

	/**
	 * The YAML path this member reads, e.g. {@code "Death.Global"}.
	 */
	public String getPath() {
		return path;
	}

	@Override
	public String toString() {
		return toString(type);
	}

	public String toString(Type type) {
		String data;

		if (isList) data = convertFromList(provider.getStringList(path));
		else data = provider.getString(path);

		if (data == null) return "<missing: " + path + ">";

		return getValue(type, data);
	}

	public List<String> toStringList() {
		List<String> list = provider.getStringList(path);

		list.replaceAll(data -> getValue(type, data));

		return list;
	}

	private String getValue(Type type, String data) {
		String value;

		switch (type) {
			case PREFIX -> value = GanglandChatUtil.prefixMessage(data);
			case COMMAND -> value = GanglandChatUtil.commandMessage(data);
			case ERROR -> value = GanglandChatUtil.errorMessage(data);
			case INFORMATION -> value = GanglandChatUtil.informationMessage(data);
			case OTHER -> value = GanglandChatUtil.color(data);
			default -> value = data;
		}

		return value;
	}

	private String convertFromList(List<String> data) {
		return String.join("\n", data);
	}

	public enum Type {

		PREFIX,
		COMMAND,
		ERROR,
		INFORMATION,
		OTHER,
		NO_CHANGE

	}

}

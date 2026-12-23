package kore.botssdk.fragment.botchat;

import static android.content.Context.ACTIVITY_SERVICE;
import static android.content.Context.RECEIVER_NOT_EXPORTED;
import static kore.botssdk.activity.GenericWebViewActivity.EXTRA_HEADER;
import static kore.botssdk.activity.GenericWebViewActivity.EXTRA_URL;

import android.annotation.SuppressLint;
import android.app.ActivityManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentTransaction;
import androidx.lifecycle.ViewModelProvider;

import com.google.gson.Gson;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;

import kore.botssdk.R;
import kore.botssdk.activity.GenericWebViewActivity;
import kore.botssdk.activity.NewBotChatActivity;
import kore.botssdk.bot.BotClient;
import kore.botssdk.dialogs.TemplateBottomSheetFragment;
import kore.botssdk.event.KoreEventCenter;
import kore.botssdk.fragment.content.BaseContentFragment;
import kore.botssdk.fragment.content.NewBotContentFragment;
import kore.botssdk.fragment.footer.BaseFooterFragment;
import kore.botssdk.fragment.footer.ComposeFooterFragment;
import kore.botssdk.fragment.header.BaseHeaderFragment;
import kore.botssdk.fragment.header.BotHeaderFragment;
import kore.botssdk.listener.BaseSocketConnectionManager;
import kore.botssdk.listener.BotChatCloseListener;
import kore.botssdk.listener.BotChatViewListener;
import kore.botssdk.listener.BotSocketConnectionManager;
import kore.botssdk.listener.ComposeFooterInterface;
import kore.botssdk.listener.InvokeGenericWebViewInterface;
import kore.botssdk.models.BaseBotMessage;
import kore.botssdk.models.BotRequest;
import kore.botssdk.models.BotResponse;
import kore.botssdk.models.BrandingModel;
import kore.botssdk.net.BrandingRestBuilder;
import kore.botssdk.net.RestBuilder;
import kore.botssdk.net.SDKConfig;
import kore.botssdk.net.SDKConfiguration;
import kore.botssdk.net.WebHookRestBuilder;
import kore.botssdk.pushnotification.PushNotificationRegister;
import kore.botssdk.utils.BundleConstants;
import kore.botssdk.utils.BundleUtils;
import kore.botssdk.utils.ClosingService;
import kore.botssdk.utils.LogUtils;
import kore.botssdk.utils.StringUtils;
import kore.botssdk.viewmodels.chat.BotChatViewModel;
import kore.botssdk.viewmodels.chat.BotChatViewModelFactory;

@SuppressWarnings("UnKnownNullness")
public class BotChatFragment extends Fragment implements BotChatViewListener, ComposeFooterInterface, InvokeGenericWebViewInterface {
    private ProgressBar taskProgressBar;
    private String jwt;
    BotClient botClient;
    private BaseHeaderFragment botHeaderFragment;
    BaseContentFragment botContentFragment;
    private BaseFooterFragment baseFooterFragment;
    SharedPreferences sharedPreferences;
    private BotChatViewModel mViewModel;
    boolean isAgentTransfer;
    private boolean agentCloseEventSent;
    private BotChatFragmentListener fragmentListener;
    BotChatCloseListener activityCloseListener;
    private String botName = SDKConfiguration.Client.bot_name;

    private final BroadcastReceiver onDestroyReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (isAgentTransfer && botClient != null && !agentCloseEventSent) {
                botClient.sendAgentCloseMessage("", SDKConfiguration.Client.bot_name, SDKConfiguration.Client.bot_id);
                agentCloseEventSent = true;
            }

            LogUtils.e("onDestroyReceiver", "onDestroyReceiver called");
            SharedPreferences.Editor editor = sharedPreferences.edit();
            editor.putBoolean(BundleConstants.IS_RECONNECT, false);
            editor.putInt(BotResponse.HISTORY_COUNT, 0);
            editor.apply();
        }
    };

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.bot_chat_layout, null);
        botClient = new BotClient(requireContext());

        BotChatViewModelFactory factory = new BotChatViewModelFactory(requireContext(), botClient, BotChatFragment.this);
        mViewModel = new ViewModelProvider(this, factory).get(BotChatViewModel.class);

        findViews(view);
        getBundleInfo();

        mViewModel.connectToBot(sharedPreferences.getBoolean(BundleConstants.IS_RECONNECT, false));

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requireContext().registerReceiver(onDestroyReceiver, new IntentFilter(BundleConstants.DESTROY_EVENT), RECEIVER_NOT_EXPORTED);
        } else {
            requireContext().registerReceiver(onDestroyReceiver, new IntentFilter(BundleConstants.DESTROY_EVENT));
        }

        requireContext().startService(new Intent(requireContext(), ClosingService.class));
        return view;
    }

    private void getBundleInfo() {
        Bundle bundle = getArguments();
        if (bundle != null) {
            jwt = bundle.getString(BundleUtils.JWT_TKN, "");
        }
    }

    private void findViews(View view) {
        taskProgressBar = view.findViewById(R.id.taskProgressBar);
        sharedPreferences = requireContext().getSharedPreferences(BotResponse.THEME_NAME, Context.MODE_PRIVATE);
        RestBuilder.setContext(requireContext());
        WebHookRestBuilder.setContext(requireContext());
        BrandingRestBuilder.setContext(requireContext());

        if (SDKConfig.isShowHeader()) {
            botHeaderFragment = SDKConfig.getCustomHeaderFragment();
            if (botHeaderFragment == null) botHeaderFragment = new BotHeaderFragment();
            botHeaderFragment.setComposeFooterInterface(this);
            botHeaderFragment.setInvokeGenericWebViewInterface(this);

            FragmentTransaction transaction = getChildFragmentManager().beginTransaction();
            transaction.add(R.id.header_container, botHeaderFragment);
            transaction.commitNow();
            if (botHeaderFragment.getMinimize() != null) {
                botHeaderFragment.getMinimize().setVisibility(SDKConfig.isIsShowHeaderMinimize() ? View.VISIBLE : View.GONE);
                botHeaderFragment.getMinimize().setOnClickListener(v -> botHeaderFragment.handleCloseClick(this::showCloseAlert));
            }
        }

        FragmentTransaction fragmentTransaction = getChildFragmentManager().beginTransaction();
        //Add Bot Content Fragment
        BaseContentFragment customContentFragment = SDKConfig.getCustomContentFragment();
        botContentFragment = customContentFragment != null ? customContentFragment : new NewBotContentFragment();
        botContentFragment.setArguments(getArguments());
        botContentFragment.setComposeFooterInterface(this);
        botContentFragment.setInvokeGenericWebViewInterface(this);
        fragmentTransaction.add(R.id.chatLayoutContentContainer, botContentFragment).commit();

        //Add Bot Compose Footer Fragment
        fragmentTransaction = getChildFragmentManager().beginTransaction();
        BaseFooterFragment customFooterFragment = SDKConfig.getCustomFooterFragment();
        baseFooterFragment = customFooterFragment != null ? customFooterFragment : new ComposeFooterFragment();
        baseFooterFragment.setArguments(getArguments());
        baseFooterFragment.setComposeFooterInterface(this);
        baseFooterFragment.setBottomOptionData(mViewModel.getDataFromTxt());
        baseFooterFragment.setBotClient(botClient);
        fragmentTransaction.add(R.id.chatLayoutFooterContainer, baseFooterFragment).commit();

        setupTextToSpeech();
        KoreEventCenter.register(this);
    }

    private void setupTextToSpeech() {
        baseFooterFragment.setTtsUpdate(BotSocketConnectionManager.getInstance());
    }

    @Override
    public void addMessageToAdapter(BotResponse baseBotMessage) {
        botContentFragment.addMessageToBotChatAdapter(baseBotMessage);
        showTemplateBottomSheet(baseBotMessage);
        mViewModel.textToSpeech(baseBotMessage, baseFooterFragment.isTTSEnabled());
        botContentFragment.setQuickRepliesIntoFooter(baseBotMessage);
        botContentFragment.showCalendarIntoFooter(baseBotMessage);
    }

    @Override
    public void onConnectionStateChanged(BaseSocketConnectionManager.CONNECTION_STATE state, boolean isReconnection) {
        if (state == BaseSocketConnectionManager.CONNECTION_STATE.CONNECTED) {
            taskProgressBar.setVisibility(View.GONE);
            baseFooterFragment.enableSendButton();
        }
    }

    @Override
    public void onBrandingDetails(BrandingModel brandingModel) {
        if (brandingModel != null) {
            botName = brandingModel.getBotName();
            if (botContentFragment != null)
                botContentFragment.changeThemeBackGround(brandingModel.getWidgetBodyColor(), brandingModel.getWidgetHeaderColor(), brandingModel.getWidgetTextColor(), brandingModel.getBotName());

            if (baseFooterFragment != null)
                baseFooterFragment.changeThemeBackGround(brandingModel.getWidgetFooterColor(), brandingModel.getWidgetFooterHintColor());

            if (botHeaderFragment != null) {
                botHeaderFragment.setBrandingDetails(brandingModel);

                if(botHeaderFragment.getMinimize() != null)
                {
                    botHeaderFragment.getMinimize().setVisibility(SDKConfig.isIsShowHeaderMinimize() ? View.VISIBLE : View.GONE);
                    botHeaderFragment.getMinimize().setOnClickListener(v -> {
                        botHeaderFragment.handleCloseClick(this::showCloseAlert);
                    });
                }

            }

            sharedPreferences.edit().putString(BundleConstants.STATUS_BAR_COLOR, brandingModel.getWidgetHeaderColor()).apply();
        }
    }

    @Override
    public void updateContentListOnSend(BotRequest botRequest) {
        botContentFragment.updateContentListOnSend(botRequest);
    }

    @Override
    public void showTypingStatus() {
        botContentFragment.showTypingStatus();
    }

    @Override
    public void stopTypingStatus() {
        botContentFragment.stopTypingStatus();
    }

    @Override
    public void setIsAgentConnected(boolean isAgentConnected) {
        if (isAgentConnected) agentCloseEventSent = false;
        isAgentTransfer = isAgentConnected;
        if (baseFooterFragment != null && baseFooterFragment.isAdded())
            baseFooterFragment.setIsAgentConnected(isAgentConnected);
        if (botHeaderFragment != null && botHeaderFragment.isAdded())
            botHeaderFragment.onAgentConnected(isAgentConnected);
    }

    public void setActivityCloseListener(BotChatCloseListener activityCloseListener) {
        this.activityCloseListener = activityCloseListener;
    }

    @Override
    public void enableSendButton() {
        baseFooterFragment.enableSendButton();
    }

    @Override
    public void processPayload(String payload, BotResponse botResponse) {
        mViewModel.processPayload(payload, botResponse);
    }

    @Override
    public void displayMessage(String text, String type, String messageId) {
        mViewModel.displayMessage(text, type, messageId);
    }

    @Override
    public void updateTitleBar(BaseSocketConnectionManager.CONNECTION_STATE state) {
        switch (state) {
            case CONNECTING:
                taskProgressBar.setVisibility(View.VISIBLE);
                break;
            case CONNECTED: {
                taskProgressBar.setVisibility(View.GONE);
                baseFooterFragment.enableSendButton();
            }
            break;
            case DISCONNECTED:
            case CONNECTED_BUT_DISCONNECTED: {
                taskProgressBar.setVisibility(View.VISIBLE);
                baseFooterFragment.setDisabled(true);
                baseFooterFragment.updateUI();
            }
            break;
            default:
                taskProgressBar.setVisibility(View.GONE);
        }
    }

    @Override
    public void showReconnectionStopped() {
        DialogInterface.OnClickListener dialogClickListener = (dialog, which) -> {
            if (which == DialogInterface.BUTTON_POSITIVE) {
                BotSocketConnectionManager.killInstance();
                if (fragmentListener != null) fragmentListener.onReconnectionAttemptExceed();
            }
        };

        AlertDialog.Builder builder = new AlertDialog.Builder(requireContext());
        builder.setMessage(R.string.bot_not_connected).setCancelable(false).setPositiveButton(R.string.ok, dialogClickListener).show();
    }

    @Override
    public void getBrandingDetails() {
        mViewModel.getBrandingDetails(SDKConfiguration.Client.bot_id, jwt, "published", "1", "en_US");
    }

    @Override
    public void loadOnConnectionHistory(boolean isReconnect) {
        if (botContentFragment != null && isReconnect) {
            if (sharedPreferences.getInt(BotResponse.HISTORY_COUNT, 0) > SDKConfiguration.OverrideKoreConfig.history_batch_size)
                botContentFragment.loadChatHistory(0, SDKConfiguration.OverrideKoreConfig.history_batch_size);
            else if (sharedPreferences.getInt(BotResponse.HISTORY_COUNT, 0) > 0)
                botContentFragment.loadChatHistory(0, sharedPreferences.getInt(BotResponse.HISTORY_COUNT, 1));
            else if (SDKConfiguration.Client.history_on_network_resume)
                botContentFragment.loadReconnectionChatHistory(0, SDKConfiguration.OverrideKoreConfig.history_batch_size);
        } else if (SDKConfiguration.OverrideKoreConfig.history_initial_call && SDKConfiguration.OverrideKoreConfig.history_enable && botContentFragment != null) {
            botContentFragment.loadChatHistory(0, SDKConfiguration.OverrideKoreConfig.history_batch_size);
        }
    }

    @Override
    public void addAttachmentToAdapter(HashMap<String, String> attachmentKey) {
        baseFooterFragment.addAttachmentToAdapter(attachmentKey);
    }

    @Override
    public void uploadBulkFile(String fileName, String filePath, String extension, String filePathThumbnail, String orientation) {
    }

    @Override
    public void addStreamingMessage(String message, boolean endFlag) {
        if(!message.isBlank())
        {
            botContentFragment.addStreamingMessage(message);
            baseFooterFragment.enableOrDisableSendButton(endFlag);
        }
    }

    @Override
    public void updateMessageStatus(BotRequest botRequest) {
        botContentFragment.updateMessageStatus(botRequest);
    }

    @Override
    public void onSendClick(String message, boolean isFromUtterance) {
        if (!StringUtils.isNullOrEmpty(message)) {
            if (!SDKConfiguration.Client.isWebHook)
                BotSocketConnectionManager.getInstance().sendMessage(message);
            else {
                mViewModel.addSentMessageToChat(message);
                mViewModel.sendWebHookMessage(jwt, false, message, null);
                BotSocketConnectionManager.getInstance().stopTextToSpeech();
            }
        }
    }

    @Override
    public void onSendClick(String message, String payload, boolean isFromUtterance) {
        if (!SDKConfiguration.Client.isWebHook) {
            if (payload != null) {
                BotSocketConnectionManager.getInstance().sendPayload(message, payload);
            } else {
                BotSocketConnectionManager.getInstance().sendMessage(message);
            }
        } else {
            BotSocketConnectionManager.getInstance().stopTextToSpeech();
            if (payload != null) {
                mViewModel.addSentMessageToChat(message);
                mViewModel.sendWebHookMessage(jwt, false, payload, null);
            } else {
                mViewModel.addSentMessageToChat(message);
                mViewModel.sendWebHookMessage(jwt, false, message, null);
            }
        }
    }

    @Override
    public void onSendClick(String message, ArrayList<HashMap<String, String>> attachments, boolean isFromUtterance) {
        if (attachments != null && !attachments.isEmpty()) {
            if (!SDKConfiguration.Client.isWebHook)
                BotSocketConnectionManager.getInstance().sendAttachmentMessage(message, attachments);
            else {
                mViewModel.addSentMessageToChat(message);
                mViewModel.sendWebHookMessage(jwt, false, message, attachments);
            }
        }
    }

    @Override
    public void onSendClick(BaseBotMessage message, boolean isFromUtterance) {
        botClient.sendMessage(new Gson().toJson(message));
    }

    public void onEvent(String jwt) {
        this.jwt = jwt;
        if (SDKConfiguration.Client.isWebHook) {
            if (botContentFragment != null) botContentFragment.setJwtTokenForWebHook(jwt);
            if (baseFooterFragment != null) baseFooterFragment.setJwtToken(jwt);
            mViewModel.getWebHookMeta(jwt);
        }
    }

    @Override
    public void copyMessageToComposer(String text, boolean isForOnboard) {
        baseFooterFragment.setComposeText(text);
    }

    @Override
    public void onDeepLinkClicked(String url) {
    }

    @Override
    public void onDeleteClick(BaseBotMessage message) {
        botContentFragment.deleteMessage(message);
    }

    @Override
    public void invokeGenericWebView(String url) {
        if (url != null && !url.isEmpty()) {
            Intent intent = new Intent(getContext(), GenericWebViewActivity.class);
            intent.putExtra(EXTRA_URL, url);
            intent.putExtra(EXTRA_HEADER, !botName.isEmpty() ? botName : SDKConfiguration.Client.bot_name);
            startActivity(intent);
        }
    }

    @Override
    public void handleUserActions(String payload, HashMap<String, Object> type) {
    }

    public SharedPreferences getSharedPreferences() {
        return sharedPreferences;
    }

    @Override
    public void onDestroy() {
        if (isAgentTransfer && botClient != null && !agentCloseEventSent) {
            botClient.sendAgentCloseMessage("", SDKConfiguration.Client.bot_name, SDKConfiguration.Client.bot_id);
            agentCloseEventSent = true;
        }

        if(!SDKConfiguration.Server.notificationDeviceId.isEmpty())
            new PushNotificationRegister().unsubscribePushNotification(botClient.getUserId(), botClient.getAccessToken(), SDKConfiguration.Server.notificationDeviceId);

        if (botClient != null) botClient.disconnect();
        KoreEventCenter.unregister(this);
        super.onDestroy();
    }

    @Override
    public void onResume() {
        mViewModel.setIsActivityResumed(true);

        if (!SDKConfiguration.Client.isWebHook) {
            BotSocketConnectionManager.getInstance().checkConnectionAndRetry(requireContext());
            updateTitleBar(BotSocketConnectionManager.getInstance().getConnection_state());
        }

        mViewModel.sendReadReceipts();
        super.onResume();
    }

    public void showCloseAlert() {
        DialogInterface.OnClickListener dialogClickListener = (dialog, which) -> {
            switch (which) {
                case DialogInterface.BUTTON_NEUTRAL:
                    dialog.dismiss();
                    break;
                case DialogInterface.BUTTON_NEGATIVE:
                    closeChat();
                    break;
                case DialogInterface.BUTTON_POSITIVE:
                    if (sharedPreferences != null) {
                        SharedPreferences.Editor editor = sharedPreferences.edit();
                        editor.putBoolean("IS_RECONNECT", true);
                        editor.putInt("HISTORY_COUNT", botContentFragment.getAdapterCount());
                        editor.apply();
                        BotSocketConnectionManager.killInstance();
                        activityCloseListener.onChatBotMinimized();
                    }
            }
        };

        AlertDialog.Builder builder = new AlertDialog.Builder(requireActivity())
                .setMessage(R.string.close_or_minimize)
                .setCancelable(false)
                .setNegativeButton(R.string.close, dialogClickListener)
                .setNeutralButton(R.string.cancel, dialogClickListener);

        if (SDKConfiguration.OverrideKoreConfig.showMinimizeInCloseAlertDialog) {
            builder.setPositiveButton(R.string.minimize, dialogClickListener);
        }

        AlertDialog dialog = builder.create();
        dialog.show();

        if (SDKConfiguration.getRegular() != null) {
            // 1️⃣ Set message font
            TextView messageView = dialog.findViewById(android.R.id.message);
            if (messageView != null) {
                messageView.setTypeface(SDKConfiguration.getRegular());
            }

            // 2️⃣ Set button fonts
            Button positiveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            Button negativeButton = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
            Button neutralButton  = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);

            if (positiveButton != null) positiveButton.setTypeface(SDKConfiguration.getRegular());
            if (negativeButton != null) negativeButton.setTypeface(SDKConfiguration.getRegular());
            if (neutralButton != null)  neutralButton.setTypeface(SDKConfiguration.getRegular());
        }
    }

    @Override
    public boolean isHumanAgentConnected() {
        return isAgentTransfer;
    }

    @Override
    public void sendAgentCloseEvent() {
        closeAgentConversation();
    }

    private void closeAgentConversation() {
        if (botClient != null && isAgentTransfer && !agentCloseEventSent) {
            botClient.sendAgentCloseMessage("", SDKConfiguration.Client.bot_name, SDKConfiguration.Client.bot_id);
            agentCloseEventSent = true;
        }
        if (mViewModel != null) mViewModel.updateAgentConnectionState(false);
        else setIsAgentConnected(false);
    }

    private void closeChat() {
        if (sharedPreferences == null) return;

        if (botClient != null && isAgentTransfer && !agentCloseEventSent) {
            botClient.sendAgentCloseMessage("", SDKConfiguration.Client.bot_name, SDKConfiguration.Client.bot_id);
            agentCloseEventSent = true;
        }

        SharedPreferences.Editor editor = sharedPreferences.edit();
        editor.putBoolean(BundleConstants.IS_RECONNECT, false);
        editor.putInt(BotResponse.HISTORY_COUNT, 0);
        editor.apply();
        BotSocketConnectionManager.killInstance();
        if (activityCloseListener != null) activityCloseListener.onChatBotClosed();
    }

    private void showTemplateBottomSheet(BotResponse botResponse) {
        if (botResponse.getMessage() == null || botResponse.getMessage().get(0) == null || botResponse.getMessage().get(0).getComponent() == null ||
                botResponse.getMessage().get(0).getComponent().getPayload() == null ||
                botResponse.getMessage().get(0).getComponent().getPayload().getPayload() == null ||
                botResponse.getMessage().get(0).getComponent().getPayload().getPayload().getTemplate_type() == null ||
                !botResponse.getMessage().get(0).getComponent().getPayload().getPayload().getSliderView()) {
            return;
        }
        TemplateBottomSheetFragment bottomSheetFragment = new TemplateBottomSheetFragment();
        bottomSheetFragment.setComposeFooterInterface(this);
        bottomSheetFragment.setInvokeGenericWebViewInterface(this);
        bottomSheetFragment.show(botResponse, getChildFragmentManager());
    }

    @Override
    public void onStop() {
        mViewModel.setIsActivityResumed(false);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ActivityManager activityManager = (ActivityManager) requireContext().getSystemService(ACTIVITY_SERVICE);
            List<ActivityManager.AppTask> taskList = activityManager.getAppTasks();

            if (!taskList.isEmpty() && taskList.get(0) != null && taskList.get(0).getTaskInfo() != null && taskList.get(0).getTaskInfo().topActivity != null) {
                String topClassName = Objects.requireNonNull(taskList.get(0).getTaskInfo().topActivity).toString();
                if (!topClassName.contains(requireContext().getPackageName())) {

//                    if (botClient != null) {
//                        botClient.sendAgentCloseMessage("", SDKConfiguration.Client.bot_name, SDKConfiguration.Client.bot_id);

                        LogUtils.e("onStop", "onStop called");

                        SharedPreferences.Editor prefsEditor = requireContext().getSharedPreferences(BotResponse.THEME_NAME, Context.MODE_PRIVATE).edit();
                        String jsonObject = new Gson().toJson("");
                        prefsEditor.putString(BotResponse.AGENT_INFO_KEY, jsonObject);
                        prefsEditor.putBoolean(BundleConstants.IS_RECONNECT, false);
                        prefsEditor.putInt(BotResponse.HISTORY_COUNT, 0);
                        prefsEditor.apply();
//                    }
                }
            }
        }
        super.onStop();
    }

    @Override
    public void onStart() {
        new Handler().post(() -> BotSocketConnectionManager.getInstance().subscribe());
        super.onStart();
    }

    public void setListener(BotChatFragmentListener listener) {
        fragmentListener = listener;
    }
}

package com.supermimo.app;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;

/**
 * Linha do tempo completa das conversas do Super MiMo.
 * Mensagens organizadas por dia (Hoje, Ontem, datas...),
 * com contagem, horario e mensagem completa ao tocar.
 */
public class HistoryActivity extends AppCompatActivity {

    private MemoryStore store;
    private List<MemoryStore.ChatMessage> allMessages = new ArrayList<>();
    private TimelineAdapter adapter;
    private TextView txtSummary;
    private TextView txtEmpty;
    private RecyclerView listTimeline;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_history);

        store = new MemoryStore(this);
        allMessages = store.loadChat();

        txtSummary = findViewById(R.id.txtSummary);
        txtEmpty = findViewById(R.id.txtEmpty);
        listTimeline = findViewById(R.id.listTimeline);

        adapter = new TimelineAdapter(index -> showMessage(index));
        listTimeline.setLayoutManager(new LinearLayoutManager(this));
        listTimeline.setAdapter(adapter);

        buildTimeline();
    }

    // ---------- Monta a linha do tempo ----------
    private void buildTimeline() {
        List<TimelineAdapter.TimelineItem> items = new ArrayList<>();

        // Agrupa mensagens por dia (mantendo a ordem original)
        LinkedHashMap<String, List<Integer>> groups = new LinkedHashMap<>();
        for (int i = 0; i < allMessages.size(); i++) {
            String key = dayKey(allMessages.get(i).timestamp);
            List<Integer> list = groups.get(key);
            if (list == null) {
                list = new ArrayList<>();
                groups.put(key, list);
            }
            list.add(i);
        }

        // Monta os dias do mais recente para o mais antigo
        List<String> keys = new ArrayList<>(groups.keySet());
        for (int k = keys.size() - 1; k >= 0; k--) {
            String key = keys.get(k);
            List<Integer> indices = groups.get(key);

            TimelineAdapter.TimelineItem header = new TimelineAdapter.TimelineItem();
            header.type = TimelineAdapter.TimelineItem.TYPE_HEADER;
            header.dayLabel = dayLabel(key, allMessages.get(indices.get(0)).timestamp);
            header.count = indices.size();
            items.add(header);

            for (int idx : indices) {
                TimelineAdapter.TimelineItem msg = new TimelineAdapter.TimelineItem();
                msg.type = TimelineAdapter.TimelineItem.TYPE_MESSAGE;
                msg.chatIndex = idx;
                msg.message = allMessages.get(idx);
                items.add(msg);
            }
        }

        adapter.setItems(items);

        if (allMessages.isEmpty()) {
            txtSummary.setText("");
            txtEmpty.setText("🕘 Nenhuma conversa ainda!\nVolte ao início e vamos começar a nossa história. 💙");
            txtEmpty.setVisibility(View.VISIBLE);
            listTimeline.setVisibility(View.GONE);
        } else {
            int days = groups.size();
            txtSummary.setText("💬 " + allMessages.size() + " mensagens • 📅 " + days
                    + (days == 1 ? " dia" : " dias") + " de conversa");
            txtEmpty.setVisibility(View.GONE);
            listTimeline.setVisibility(View.VISIBLE);
        }
    }

    // ---------- Chave do dia (para agrupar) ----------
    private String dayKey(long timestamp) {
        if (timestamp <= 0) {
            return "sem_data";
        }
        SimpleDateFormat fmt = new SimpleDateFormat("yyyyMMdd", new Locale("pt", "BR"));
        return fmt.format(new Date(timestamp));
    }

    // ---------- Rotulo carinhoso do dia ----------
    private String dayLabel(String key, long timestamp) {
        if ("sem_data".equals(key) || timestamp <= 0) {
            return "Conversas anteriores";
        }

        Calendar msgCal = Calendar.getInstance();
        msgCal.setTimeInMillis(timestamp);

        Calendar today = Calendar.getInstance();

        Calendar yesterday = Calendar.getInstance();
        yesterday.add(Calendar.DAY_OF_YEAR, -1);

        SimpleDateFormat dayFmt = new SimpleDateFormat("yyyyMMdd", new Locale("pt", "BR"));
        String todayKey = dayFmt.format(today.getTime());
        String yesterdayKey = dayFmt.format(yesterday.getTime());

        if (key.equals(todayKey)) {
            return "Hoje";
        }
        if (key.equals(yesterdayKey)) {
            return "Ontem";
        }

        SimpleDateFormat labelFmt = new SimpleDateFormat("dd 'de' MMMM", new Locale("pt", "BR"));
        String label = labelFmt.format(new Date(timestamp));

        if (msgCal.get(Calendar.YEAR) != today.get(Calendar.YEAR)) {
            label += " de " + msgCal.get(Calendar.YEAR);
        }
        return label;
    }

    // ---------- Mostra a mensagem completa ----------
    private void showMessage(int chatIndex) {
        MemoryStore.ChatMessage m = allMessages.get(chatIndex);
        boolean isUser = "user".equals(m.role);

        String title = isUser ? "Você 💙" : "Mimo 🤖";
        String when = "";
        if (m.timestamp > 0) {
            SimpleDateFormat fmt = new SimpleDateFormat("dd/MM/yyyy 'às' HH:mm", new Locale("pt", "BR"));
            when = "\n\n🕘 " + fmt.format(new Date(m.timestamp));
        }

        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(m.text + when)
                .setPositiveButton("Fechar", null)
                .show();
    }
}

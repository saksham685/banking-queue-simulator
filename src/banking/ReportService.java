package banking;

import java.util.HashMap;
import java.util.Map;

public class ReportService {
    public static Map<String, Object> generateQueueReport(QueueManager qm) {
        Map<String, Object> report = new HashMap<>();
        
        synchronized (qm) {
            int totalWaiting = qm.getWaitingCount();
            int vipWaiting = qm.getVipCount();
            int normalWaiting = qm.getNormalCount();
            int servedToday = qm.getServedHistory().size();
            
            report.put("totalWaiting", totalWaiting);
            report.put("vipWaiting", vipWaiting);
            report.put("normalWaiting", normalWaiting);
            report.put("servedToday", servedToday);
            
            // Calculate active teller occupancy
            int activeTellers = 0;
            for (Teller t : qm.getTellers()) {
                if (!t.isIdle()) {
                    activeTellers++;
                }
            }
            report.put("activeTellersOccupancy", activeTellers);
        }
        
        return report;
    }
}

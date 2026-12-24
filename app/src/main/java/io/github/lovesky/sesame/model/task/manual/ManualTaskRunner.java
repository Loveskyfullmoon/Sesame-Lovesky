package io.github.lovesky.sesame.model.task.manual;

import io.github.lovesky.sesame.data.Model;
import io.github.lovesky.sesame.model.task.antFarm.AntFarm;
import io.github.lovesky.sesame.model.task.antForest.AntForestV2;
import io.github.lovesky.sesame.model.task.antOrchard.AntOrchard;
import io.github.lovesky.sesame.util.Log;

/** 手动任务执行器：运行在支付宝注入进程。 */
public final class ManualTaskRunner {

    private static final String TAG = "ManualTaskRunner";

    private ManualTaskRunner() {
    }

    public static void run(String task) {
        try {
            if (task == null) {
                return;
            }
            switch (task) {
                case "whackMole": {
                    AntForestV2 forest = Model.getModel(AntForestV2.class);
                    if (forest != null) {
                        forest.manualWhackMole(5);
                    }
                    break;
                }
                case "energyRain": {
                    AntForestV2 forest = Model.getModel(AntForestV2.class);
                    if (forest != null) {
                        forest.manualEnergyRain();
                    }
                    break;
                }
                case "sendBackAnimal": {
                    AntFarm farm = Model.getModel(AntFarm.class);
                    if (farm != null) {
                        farm.manualSendBackAnimal();
                    }
                    break;
                }
                case "farmGame": {
                    AntFarm farm = Model.getModel(AntFarm.class);
                    if (farm != null) {
                        farm.manualFarmGame();
                    }
                    break;
                }
                case "orchardAdRights": {
                    AntOrchard.runOrchardSilentRound();
                    break;
                }
                default:
                    Log.record("手动任务未知类型: " + task);
            }
        } catch (Throwable t) {
            Log.err(TAG, "manual task err: " + task, t);
        }
    }
}
